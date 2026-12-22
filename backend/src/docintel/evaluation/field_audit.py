"""Post-inference verification of a frozen five-field comparison."""


def verify_receipt_binding(report, paddle_hash, tesseract_hash):
    if report.get("receipt_sha256") != {"paddle": paddle_hash, "tesseract": tesseract_hash}:
        raise ValueError("Comparison receipt hash mismatch")


def verify_native_header(receipt, engine, version, source_hash):
    if receipt.get("engine") != engine or receipt.get("dataset") != version:
        raise ValueError("Native engine or dataset mismatch")
    if receipt.get("manifest_sha256") != source_hash:
        raise ValueError("Native manifest hash mismatch")
