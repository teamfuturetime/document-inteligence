import pytest

from docintel.evaluation import cer_audit as audit


@pytest.mark.parametrize(
    "reference,prediction,expected",
    [
        ("kitten", "sitting", 3),
        ("001", "01", 1),
        ("", "abc", 3),
        ("abc", "", 3),
        ("", "", 0),
        ("A B", "A   B", 0),
        ("abc", "ABC", 3),
    ],
)
def test_independent_distance_oracle(reference, prediction, expected):
    assert audit.edit_distance_oracle(reference, prediction) == expected


def test_edit_oracle_rejects_large_character_grid():
    audit.verify_oracle_budget("a" * 1000, "b" * 1000)
    with pytest.raises(ValueError, match="budget"):
        audit.verify_oracle_budget("a" * 1001, "b" * 1000)
    with pytest.raises(ValueError, match="budget"):
        audit.verify_oracle_budget("", "b" * 4097)


def test_oracle_agrees_with_alignment_on_small_word_pairs():
    from itertools import product

    from docintel.evaluation.region_metrics import character_edits

    words = ["".join(chars) for size in range(4) for chars in product("aáĐ", repeat=size)]
    for reference in words:
        for prediction in words:
            assert (
                audit.edit_distance_oracle(reference, prediction)
                == character_edits(reference, prediction)["edit_distance"]
            )
    assert audit.edit_distance_oracle("Mẫu", "Ma\u0302\u0303u") == 0
    assert audit.edit_distance_oracle("Đơn", "Don") == 2


def test_region_oracle_rejects_inconsistent_distance_and_ambiguous_scores():
    region = {
        "reference": "Đơn",
        "paired_scorable": True,
        "engines": {
            "paddleocr": {"text": "Don", "edits": {"reference_characters": 3, "edit_distance": 2}}
        },
    }
    audit.verify_region_oracle(region)
    region["engines"]["paddleocr"]["edits"]["edit_distance"] = 1
    with pytest.raises(ValueError, match="distance"):
        audit.verify_region_oracle(region)
    region["paired_scorable"] = False
    with pytest.raises(ValueError, match="Ambiguous"):
        audit.verify_region_oracle(region)


def test_region_binding_rejects_swapped_receipts_and_transcript_hash():
    report = {
        "report_type": "selected_region_development_diagnostic",
        "receipt_sha256": {"paddleocr": "p", "tesseract": "t"},
        "transcript_manifest_sha256": "m",
    }
    audit.verify_region_binding(report, "p", "t", "m")
    with pytest.raises(ValueError, match="receipt hash"):
        audit.verify_region_binding(report, "t", "p", "m")
    with pytest.raises(ValueError, match="manifest hash"):
        audit.verify_region_binding(report, "p", "t", "other")


def test_region_coverage_cannot_hide_unavailable_samples():
    expected = {
        "annotated_samples": ["HD04", "HD09"],
        "requested_regions": 2,
        "unavailable_samples": [
            {
                "sample": "HD09",
                "region_count": 1,
                "statuses": {"paddleocr": "failed", "tesseract": "inferred"},
            }
        ],
    }
    audit.verify_region_coverage(dict(expected), expected)
    report = {**expected, "unavailable_samples": []}
    with pytest.raises(ValueError, match="unavailable_samples"):
        audit.verify_region_coverage(report, expected)


def test_region_reconstruction_rejects_text_token_and_status_mutations():
    from copy import deepcopy

    from docintel.evaluation.region_metrics import compare_region

    row = {
        "sample": "HD04",
        **compare_region(
            {"region_id": "number", "box": [0, 0, 20, 20], "text": "001"},
            {
                "paddleocr": {"tokens": [{"token_id": "a", "box": [1, 1, 10, 10], "text": "001"}]},
                "tesseract": {"tokens": []},
            },
        ),
    }
    expected = {"regions": [row]}
    audit.verify_reconstructed_regions(deepcopy(expected), expected)
    for key, value in (("text", "999"), ("token_ids", ["other"]), ("status", "missing")):
        report = deepcopy(expected)
        report["regions"][0]["engines"]["paddleocr"][key] = value
        with pytest.raises(ValueError, match="HD04/number"):
            audit.verify_reconstructed_regions(report, expected)


def test_summary_verification_requires_per_sample_metrics_for_expanded_report():
    expected = {"summary": {"paired_regions": 1}, "by_sample": {"HD04": {"paired_regions": 1}}}
    audit.verify_region_summaries(dict(expected), expected)
    with pytest.raises(ValueError, match="per-image"):
        audit.verify_region_summaries({"summary": expected["summary"]}, expected)
    audit.verify_region_summaries({"summary": expected["summary"]}, expected, legacy=True)
    with pytest.raises(ValueError, match="global CER"):
        audit.verify_region_summaries({"summary": {}}, expected, legacy=True)


def test_outcome_verification_rejects_forged_winner_or_missing_ambiguity():
    expected = {
        "paired_outcomes": {
            "paddle_better": [{"sample": "HD04", "region_id": "number"}],
            "tesseract_better": [],
            "equal": [],
            "ambiguous": [],
        }
    }
    audit.verify_region_outcomes(dict(expected), expected)
    with pytest.raises(ValueError, match="outcomes mismatch"):
        audit.verify_region_outcomes({"paired_outcomes": {}}, expected)
    with pytest.raises(ValueError, match="outcomes mismatch"):
        audit.verify_region_outcomes({}, expected)
    audit.verify_region_outcomes({}, expected, legacy=True)


def test_preflight_rejects_oversized_inside_region_before_reconstruction():
    record = {"sample_id": "HD04", "regions": [{"box": [0, 0, 20, 20], "text": "a" * 1001}]}
    row = {
        "status": "inferred",
        "prediction": {"tokens": [{"box": [1, 1, 10, 10], "token_id": "long", "text": "b" * 1000}]},
    }
    with pytest.raises(ValueError, match="budget"):
        audit.preflight_region_budget([record], [{"HD04": row}, {"HD04": row}])
    audit.preflight_region_budget([record], [{"HD04": row}, {"HD04": {"status": "failed"}}])
