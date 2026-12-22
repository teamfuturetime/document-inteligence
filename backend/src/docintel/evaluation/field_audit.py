"""Post-inference verification of a frozen five-field comparison."""


def verify_receipt_binding(report, paddle_hash, tesseract_hash):
    if report.get("receipt_sha256") != {"paddle": paddle_hash, "tesseract": tesseract_hash}:
        raise ValueError("Comparison receipt hash mismatch")
