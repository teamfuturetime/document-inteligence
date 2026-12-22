from document_pipeline.config import PipelineConfig

from docintel.config import ROOT
from docintel.evaluation.phase_inputs import prepare_corpus


def test_prepare_verified_corpus_retains_missing_sample_ids(tmp_path):
    output = tmp_path / "prepared"
    manifest = prepare_corpus(ROOT / "data/gemini-invoices", output, PipelineConfig())
    assert len(manifest["records"]) == 10
    assert [row["sample"] for row in manifest["records"] if row["status"] == "prepared"] == [
        "HD04",
        "HD09",
        "HD10",
    ]
    assert {file.name for file in output.glob("*.png")} == {"HD04.png", "HD09.png", "HD10.png"}


def test_isolated_prepared_reader_rejects_tampered_image(tmp_path):
    import importlib.util

    import pytest

    spec = importlib.util.spec_from_file_location(
        "phase_input", ROOT / "pipeline/paddle/phase_input.py"
    )
    assert spec and spec.loader
    reader = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(reader)
    output = tmp_path / "prepared"
    prepare_corpus(ROOT / "data/gemini-invoices", output, PipelineConfig())
    assert len(reader.load_prepared(output)) == 3
    image = output / "HD04.png"
    image.write_bytes(image.read_bytes() + b"altered")
    with pytest.raises(ValueError, match="hash mismatch"):
        reader.load_prepared(output)


def test_profile_phase_keeps_result_and_separate_clock_units(monkeypatch):
    import importlib.util

    spec = importlib.util.spec_from_file_location(
        "phase_timing", ROOT / "pipeline/paddle/phase_timing.py"
    )
    assert spec and spec.loader
    timing = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(timing)
    wall, cpu = iter((10.0, 12.0)), iter((20.0, 20.5))
    monkeypatch.setattr(timing.time, "perf_counter", lambda: next(wall))
    monkeypatch.setattr(timing.time, "process_time", lambda: next(cpu))
    result, measurement = timing.measure_phase(lambda value: value * 2, 3)
    assert result == 6
    assert measurement == {"wall_seconds": 2.0, "cpu_seconds": 0.5}


def test_profile_images_reuses_same_callable_and_records_all_rounds():
    import importlib.util

    spec = importlib.util.spec_from_file_location(
        "phase_timing", ROOT / "pipeline/paddle/phase_timing.py"
    )
    assert spec and spec.loader
    timing = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(timing)
    calls = []
    row = {"sample": "HD04", "input_sha256": "a", "prepared_sha256": "b"}

    def infer(image):
        calls.append(image)
        return 2

    observed = timing.profile_images([(row, b"image")], lambda data: data, infer, 3)
    assert calls == [b"image"] * 4
    assert [item["round"] for item in observed] == [0, 1, 2, 3]
    assert [item["phase"] for item in observed] == ["first", "repeat", "repeat", "repeat"]
    assert all(item["line_count"] == 2 for item in observed)


def test_tesseract_control_uses_shared_prepared_bytes(monkeypatch, tmp_path):
    from docintel.evaluation import phase_tesseract

    output = tmp_path / "prepared"
    manifest = prepare_corpus(ROOT / "data/gemini-invoices", output, PipelineConfig())
    metadata = {"engine_version": "unit-test"}
    calls = []
    monkeypatch.setattr(phase_tesseract, "probe", lambda *_: metadata)

    def recognize(page, *_):
        calls.append(page.png)
        return (), metadata

    monkeypatch.setattr(phase_tesseract, "recognize", recognize)
    result = phase_tesseract.profile_tesseract(output, manifest, "mock", tmp_path, 3)
    assert result["persistent_model"] is False
    assert len(result["observations"]) == 12
    assert calls[0] == (output / "HD04.png").read_bytes()


def test_phase_paddle_subprocess_propagates_timeout(monkeypatch, tmp_path):
    import subprocess
    from types import SimpleNamespace

    import pytest

    from docintel.evaluation import phase_paddle

    runtime = SimpleNamespace(python=tmp_path / "python", worker=tmp_path / "recognize.py")
    monkeypatch.setattr(
        phase_paddle, "verify_paddle_assets", lambda _: {"det": tmp_path, "rec": tmp_path}
    )

    def timed_out(*args, **kwargs):
        raise subprocess.TimeoutExpired("test", 1)

    monkeypatch.setattr(phase_paddle.subprocess, "run", timed_out)
    with pytest.raises(RuntimeError, match="timed out"):
        phase_paddle.profile_paddle(runtime, tmp_path, 3)


def test_phase_validation_rejects_duplicate_and_invalid_durations():
    import pytest

    from docintel.evaluation.phase_summary import validate_observations

    manifest = {
        "records": [
            {"sample": "HD04", "status": "prepared", "input_sha256": "a", "prepared_sha256": "b"}
        ]
    }
    rows = [
        {
            "round": index,
            "sample": "HD04",
            "phase": "first" if index == 0 else "repeat",
            "input_sha256": "a",
            "prepared_sha256": "b",
            "request_wall_seconds": 1.0,
            "word_count": 2,
        }
        for index in range(4)
    ]
    result = {"engine": "tesseract", "observations": rows}
    assert len(validate_observations(result, manifest, 3)) == 4
    with pytest.raises(ValueError, match="Duplicate"):
        validate_observations({**result, "observations": rows + [rows[0]]}, manifest, 3)
    rows[2]["request_wall_seconds"] = float("nan")
    with pytest.raises(ValueError, match="Invalid phase"):
        validate_observations(result, manifest, 3)


def test_phase_summary_separates_initialization_first_and_repeats():
    from docintel.evaluation.phase_summary import summarize_phases

    manifest = {
        "records": [
            {"sample": "HD04", "status": "prepared", "input_sha256": "a", "prepared_sha256": "b"}
        ]
    }
    shared = [
        {
            "round": index,
            "sample": "HD04",
            "phase": "first" if index == 0 else "repeat",
            "input_sha256": "a",
            "prepared_sha256": "b",
        }
        for index in range(4)
    ]
    paddle = {
        "engine": "paddleocr",
        "initialization": {"wall_seconds": 5, "cpu_seconds": 4},
        "observations": [
            {
                **row,
                "decode": {"wall_seconds": 0.1, "cpu_seconds": 0.1},
                "recognition": {"wall_seconds": 2 if row["round"] == 0 else 1, "cpu_seconds": 3},
                "line_count": 4,
            }
            for row in shared
        ],
    }
    tesseract = {
        "engine": "tesseract",
        "probe_wall_seconds": 0.2,
        "observations": [{**row, "request_wall_seconds": 1, "word_count": 8} for row in shared],
    }
    summary = summarize_phases(paddle, tesseract, manifest, 3)
    assert summary["initialization"]["wall_seconds"] == 5
    assert summary["phases"]["first"]["paddle_recognition_wall_mean_seconds"] == 2
    assert summary["phases"]["repeat"]["paddle_recognition_wall_mean_seconds"] == 1
    assert summary["phases"]["repeat"]["paired_observations"] == 3
    assert not summary["complete"]
