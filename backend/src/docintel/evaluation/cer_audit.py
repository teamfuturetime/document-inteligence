"""Verify selected-region accuracy from frozen native tokens and annotations."""

from docintel.evaluation.region_metrics import normalize_text


def edit_distance_oracle(reference: str, prediction: str) -> int:
    reference, prediction = normalize_text(reference), normalize_text(prediction)
    verify_oracle_budget(reference, prediction)
    previous = list(range(len(prediction) + 1))
    for i, reference_char in enumerate(reference, 1):
        current = [i]
        for j, prediction_char in enumerate(prediction, 1):
            current.append(
                min(
                    previous[j] + 1,
                    current[-1] + 1,
                    previous[j - 1] + (reference_char != prediction_char),
                )
            )
        previous = current
    return previous[-1]


def verify_oracle_budget(reference: str, prediction: str) -> None:
    # Selected regions are short labels/single lines; cap the DP work before allocation.
    if (
        len(reference) > 4096
        or len(prediction) > 4096
        or len(reference) * len(prediction) > 1_000_000
    ):
        raise ValueError("Region edit oracle exceeds character budget")


def verify_region_oracle(region):
    if not region["paired_scorable"]:
        if any("edits" in result for result in region["engines"].values()):
            raise ValueError("Ambiguous region must not include edit counts")
        return

    reference = normalize_text(region["reference"])
    for result in region["engines"].values():
        edits = result["edits"]
        if edits["reference_characters"] != len(reference):
            raise ValueError("Region reference denominator mismatch")
        if edits["edit_distance"] != edit_distance_oracle(reference, result["text"]):
            raise ValueError("Independent region edit distance mismatch")


def verify_region_binding(report, paddle_hash, tesseract_hash, transcript_hash):
    if report.get("report_type") != "selected_region_development_diagnostic":
        raise ValueError("Unexpected region report type")
    if report.get("receipt_sha256") != {"paddleocr": paddle_hash, "tesseract": tesseract_hash}:
        raise ValueError("Region native receipt hash mismatch")
    if report.get("transcript_manifest_sha256") != transcript_hash:
        raise ValueError("Region transcript manifest hash mismatch")


def verify_region_coverage(report, expected):
    for key in ("annotated_samples", "requested_regions", "unavailable_samples"):
        if report.get(key) != expected[key]:
            raise ValueError(f"Recomputed region coverage mismatch: {key}")


def verify_reconstructed_regions(report, expected):
    rows = report["regions"]
    reference_rows = expected["regions"]
    keys = [(row["sample"], row["region_id"]) for row in rows]
    expected_keys = [(row["sample"], row["region_id"]) for row in reference_rows]
    if keys != expected_keys or len(set(keys)) != len(keys):
        raise ValueError("Reconstructed region identity or coverage mismatch")
    for row, reconstructed in zip(rows, reference_rows, strict=True):
        if row != reconstructed:
            raise ValueError(f"Reconstructed region mismatch: {row['sample']}/{row['region_id']}")
        verify_region_oracle(row)


def verify_region_summaries(report, expected, legacy=False):
    if report.get("summary") != expected["summary"]:
        raise ValueError("Recomputed global CER mismatch")
    if legacy:
        if "by_sample" in report:
            raise ValueError("Legacy report unexpectedly contains per-image summary")
    elif report.get("by_sample") != expected["by_sample"]:
        raise ValueError("Recomputed per-image CER mismatch")


def verify_region_outcomes(report, expected, legacy=False):
    if legacy:
        if "paired_outcomes" in report:
            raise ValueError("Legacy report unexpectedly contains paired outcomes")
    elif report.get("paired_outcomes") != expected["paired_outcomes"]:
        raise ValueError("Recomputed paired region outcomes mismatch")


def preflight_region_budget(records, indexed_predictions):
    from docintel.evaluation.region_metrics import region_text

    for record in records:
        sample = record["sample_id"]
        rows = [index[sample] for index in indexed_predictions]
        if any(row["status"] != "inferred" for row in rows):
            continue
        for region in record["regions"]:
            for row in rows:
                result = region_text(row["prediction"]["tokens"], region["box"])
                if result["status"] != "ambiguous":
                    verify_oracle_budget(normalize_text(region["text"]), result["text"])
