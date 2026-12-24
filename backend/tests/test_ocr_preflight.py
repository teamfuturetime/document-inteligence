import pytest

from docintel.evaluation import ocr_preflight as preflight


def test_source_identity_records_dirty_checkout(monkeypatch):
    monkeypatch.setattr(
        preflight, "command_output", lambda cmd, **kw: "abc" if "rev-parse" in cmd else "M file"
    )
    assert preflight.source_identity(".") == {"git_commit": "abc", "clean": False}


def test_host_identity_has_no_account_or_environment_dump():
    data = preflight.host_identity()
    assert set(data) == {
        "os",
        "release",
        "architecture",
        "logical_cpus",
        "backend_python",
        "implementation",
    }


def test_paddle_assets_rejects_missing_weights(tmp_path):
    from document_pipeline.paddle_assets import PaddleAssetError

    from docintel.config import ROOT

    with pytest.raises(PaddleAssetError, match="Missing"):
        preflight.paddle_assets(ROOT, tmp_path)


def test_tessdata_missing_model_fails(tmp_path):
    from docintel.config import ROOT

    with pytest.raises(ValueError, match="Tesseract model invalid"):
        preflight.tessdata_identity(ROOT, tmp_path)


def test_tesseract_probe_requires_both_languages(monkeypatch):
    monkeypatch.setattr(
        preflight,
        "command_output",
        lambda cmd, **kw: "tesseract 5.4.0" if "--version" in cmd else "eng",
    )
    with pytest.raises(ValueError, match="languages"):
        preflight.tesseract_probe("tesseract", ".")


def test_corpus_reports_all_requested_samples():
    from docintel.config import ROOT

    result = preflight.corpus_identity(ROOT)
    assert len(result["statuses"]) == 10
    assert result["verified"] == sum(x == "verified" for x in result["statuses"].values())


def test_paddle_probe_rejects_wrong_device(tmp_path, monkeypatch):
    import json

    p = tmp_path / "python.exe"
    p.touch()
    monkeypatch.setattr(
        preflight,
        "command_output",
        lambda *a, **kw: json.dumps(
            {
                "status": "initialized",
                "versions": {"paddlepaddle": "3.3.1", "paddleocr": "3.6.0", "paddlex": "3.6.0"},
                "device": "gpu",
                "threads": 4,
            }
        ),
    )
    with pytest.raises(ValueError, match="identity"):
        preflight.paddle_probe(tmp_path, p, {"det": tmp_path, "rec": tmp_path})


def test_preflight_failure_retains_timeout_without_secret_text():
    import subprocess

    def fail():
        raise subprocess.TimeoutExpired(["secret"], 1)

    assert preflight.run_check("probe", fail) == {
        "check": "probe",
        "status": "failed",
        "error": "timeout",
    }
    assert preflight.run_check("probe", lambda: 1)["result"] == 1


def test_windows_native_version_prefix_is_accepted(monkeypatch):
    monkeypatch.setattr(
        preflight,
        "command_output",
        lambda cmd, **kw: "tesseract v5.4.0.20240606" if "--version" in cmd else "eng\nvie",
    )
    assert preflight.tesseract_probe("tesseract", ".")["languages"] == ["eng", "vie"]


def test_corpus_integrity_distinguishes_missing_unregistered_from_corruption(tmp_path):
    import shutil

    from docintel.config import ROOT

    dataset = tmp_path / "data/gemini-invoices"
    shutil.copytree(ROOT / "data/gemini-invoices", dataset)
    assert preflight.corpus_identity(tmp_path)["integrity_ok"]
    image = dataset / "images/HD04.png"
    image.write_bytes(b"corrupt")
    result = preflight.corpus_identity(tmp_path)
    assert result["statuses"]["HD04"] == "hash_mismatch"
    assert result["verified"] == 2 and not result["integrity_ok"]
    for path in (dataset / "images").glob("*.png"):
        path.unlink()
    result = preflight.corpus_identity(tmp_path)
    assert result["verified"] == 0 and not result["integrity_ok"]


@pytest.mark.parametrize("payload", ['{"models":null}', "[]"])
def test_malformed_model_manifest_is_structured_failure(tmp_path, payload):
    manifest = tmp_path / "pipeline/paddle/models.json"
    manifest.parent.mkdir(parents=True)
    manifest.write_text(payload, encoding="utf-8")
    result = preflight.run_check(
        "paddle_assets", lambda: preflight.paddle_assets(tmp_path, tmp_path)
    )
    assert result == {"check": "paddle_assets", "status": "failed", "error": "ValueError"}


def test_cli_emits_all_checks_when_manifest_invalid(tmp_path, monkeypatch):
    import json
    import sys

    from docintel.config import ROOT

    monkeypatch.syspath_prepend(str(ROOT / "scripts"))
    import verify_ocr_preflight as cli

    manifest = tmp_path / "pipeline/paddle/models.json"
    manifest.parent.mkdir(parents=True)
    manifest.write_text('{"models":null}', encoding="utf-8")
    monkeypatch.setattr(cli, "ROOT", tmp_path)
    monkeypatch.setattr(preflight, "source_identity", lambda root: {"clean": True})
    monkeypatch.setattr(
        preflight, "corpus_identity", lambda root: {"integrity_ok": True, "complete": False}
    )
    monkeypatch.setattr(preflight, "tessdata_identity", lambda *args: {})
    monkeypatch.setattr(preflight, "tesseract_probe", lambda *args: {})
    output = tmp_path / "report.json"
    monkeypatch.setattr(sys, "argv", ["verify_ocr_preflight.py", "--output", str(output)])
    assert cli.main() == 1
    report = json.loads(output.read_bytes())
    assert not report["ready"]
    assert len(report["checks"]) == 7
    assert report["checks"][3] == {
        "check": "paddle_assets",
        "status": "failed",
        "error": "ValueError",
    }
    assert report["checks"][-1] == {
        "check": "paddle_cpu",
        "status": "blocked",
        "error": "model_assets",
    }
