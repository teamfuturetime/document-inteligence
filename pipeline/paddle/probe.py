"""Initialize pinned Paddle models in the isolated CPython 3.12 CPU process."""

import argparse
import importlib.metadata
import json
import os
import sys
from pathlib import Path


def deny_network(event: str, args: tuple) -> None:
    if event in {
        "socket.connect",
        "socket.connect_ex",
        "socket.getaddrinfo",
        "socket.gethostbyname",
    }:
        raise RuntimeError("Network access is forbidden during the Paddle CPU probe")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--det", type=Path, required=True)
    parser.add_argument("--rec", type=Path, required=True)
    args = parser.parse_args()
    if sys.version_info[:2] != (3, 12):
        parser.exit(1, "Paddle CPU profile requires CPython 3.12\n")
    for role, path in (("detector", args.det), ("recognizer", args.rec)):
        if not path.is_dir():
            parser.exit(1, f"Missing {role} model directory\n")
    os.environ["PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK"] = "True"
    sys.addaudithook(deny_network)
    versions = {
        name: importlib.metadata.version(name) for name in ("paddlepaddle", "paddleocr", "paddlex")
    }
    from paddleocr import PaddleOCR

    ocr = PaddleOCR(
        text_detection_model_name="PP-OCRv5_mobile_det",
        text_detection_model_dir=str(args.det.resolve()),
        text_recognition_model_name="latin_PP-OCRv5_mobile_rec",
        text_recognition_model_dir=str(args.rec.resolve()),
        use_doc_orientation_classify=False,
        use_doc_unwarping=False,
        use_textline_orientation=False,
        device="cpu",
        cpu_threads=4,
        enable_mkldnn=False,
    )
    if ocr is None:
        raise RuntimeError("Paddle CPU initialization failed")
    print(
        json.dumps({"status": "initialized", "versions": versions, "device": "cpu", "threads": 4})
    )


if __name__ == "__main__":
    main()
