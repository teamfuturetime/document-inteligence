"""Cross-check independently verified OCR reports."""


def check_bindings(decision, fields, regions):
    hashes = decision["receipt_sha256"]
    if fields["receipt_sha256"] != {
        "paddle": hashes["paddle"],
        "tesseract": hashes["tesseract"],
    } or regions["receipt_sha256"] != {
        "paddleocr": hashes["paddle"],
        "tesseract": hashes["tesseract"],
    }:
        raise ValueError("Native receipt cross-binding mismatch")
    for key, actual in (
        ("comparison", fields["comparison_sha256"]),
        ("regions", regions["region_report_sha256"]),
        ("transcript-manifest", regions["transcript_manifest_sha256"]),
    ):
        if hashes[key] != actual:
            raise ValueError("Derived receipt cross-binding mismatch")
    if fields["source_manifest_sha256"] != regions["source_manifest_sha256"]:
        raise ValueError("Source manifest cross-binding mismatch")


def check_coverage(decision, fields):
    status = decision["decision"]
    coverage = fields["coverage"]
    count = status["paired_samples"]
    if (
        coverage["requested_samples"] != status["requested_samples"]
        or coverage["paired_count"] != count
        or coverage["paired_field_count"] != count * 5
        or coverage["complete"] != status["full_corpus"]
    ):
        raise ValueError("Cross-report sample coverage mismatch")
    if sorted(row["sample"] for row in coverage["unpaired"]) != sorted(status["missing_samples"]):
        raise ValueError("Cross-report unpaired cohort mismatch")


def check_fields(decision, fields):
    comparison = decision["comparison"]
    if (
        comparison["metrics"] != fields["metrics"]
        or comparison["field_instances"] != fields["coverage"]["paired_field_count"]
        or comparison["paired_images"] != fields["coverage"]["paired_count"]
    ):
        raise ValueError("Independent field metrics mismatch")


def check_regions(decision, regions):
    summary = regions["summary"]
    if summary != decision["regions"]:
        raise ValueError("Independent CER summary mismatch")
    counts = regions["outcome_counts"]
    if (
        sum(counts[key] for key in ("paddle_better", "tesseract_better", "equal"))
        != summary["paired_regions"]
        or counts["ambiguous"] != summary["ambiguous_regions"]
    ):
        raise ValueError("Region outcome denominator mismatch")
    if (
        sum(row["paired_regions"] for row in regions["by_sample"].values())
        != summary["paired_regions"]
    ):
        raise ValueError("Region per-image denominator mismatch")


def check_resources(decision):
    count = decision["decision"]["paired_samples"]
    performance = decision["performance"]
    phases = decision["phases"]
    if (
        performance["sample_count"] != count
        or phases["sample_count"] != count
        or performance["complete"] != decision["decision"]["full_corpus"]
        or phases["complete"] != decision["decision"]["full_corpus"]
    ):
        raise ValueError("Resource sample coverage mismatch")
    if (
        phases["phases"]["first"]["paired_observations"] != count
        or phases["phases"]["repeat"]["paired_observations"] != count * phases["repeat_rounds"]
    ):
        raise ValueError("Phase observation denominator mismatch")


def acceptance_gates(decision):
    status = decision["decision"]
    gates = {
        "full_corpus": status["full_corpus"],
        "independent_native_reproduction": status["independent_reviewer_reproduction"]
        == "verified",
        "owner_decision": status["owner_adoption_decision"] == "approved",
    }
    return {
        "evidence_verified": True,
        "acceptance_complete": all(gates.values()) and status["acceptance_complete"],
        "gates": gates,
        "missing_samples": status["missing_samples"],
    }


def verify_acceptance(decision, fields, regions):
    check_bindings(decision, fields, regions)
    check_coverage(decision, fields)
    check_fields(decision, fields)
    check_regions(decision, regions)
    check_resources(decision)
    return {
        "report_type": "ocr_acceptance_verification",
        **acceptance_gates(decision),
        "field_metrics": fields["metrics"],
        "region_metrics": regions["summary"],
        "coverage": fields["coverage"],
        "native_workflow": decision["native_workflow"],
    }


def acceptance_exit_code(report, require_complete):
    return 2 if require_complete and not report["acceptance_complete"] else 0


def check_resource_rounds(rows, summary):
    valid = summary["valid_rounds"]
    if len(valid) != len(set(valid)) or 0 not in valid or len(valid) < 4:
        raise ValueError("Insufficient paired resource rounds")
    for row in rows:
        index = row["round"]
        if (
            type(index) is not int
            or index < 0
            or row["phase"] != ("first" if index == 0 else "repeat")
        ):
            raise ValueError("Resource round phase mismatch")
    for engine in ("paddleocr", "tesseract"):
        observed = [
            row["round"] for row in rows if row["engine"] == engine and row["round"] in valid
        ]
        if sorted(observed) != sorted(valid):
            raise ValueError("Resource engine round coverage mismatch")
        if (
            summary[engine]["repeat_rounds"] != len(valid) - 1
            or summary[engine]["first_wall_seconds"] is None
            or summary[engine]["wall_seconds_mean"] is None
        ):
            raise ValueError("Resource repeat summary mismatch")
