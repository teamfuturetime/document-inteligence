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
