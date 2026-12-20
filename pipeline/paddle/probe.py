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
        "socket.gethostbyname_ex",
        "socket.gethostbyaddr",
        "socket.getnameinfo",
        "socket.sendto",
        "socket.sendmsg",
    }:
        raise RuntimeError("Network access is forbidden during the Paddle CPU probe")


def initialize(det: Path, rec: Path):
    if sys.version_info[:2] != (3, 12):
        raise RuntimeError("Paddle CPU profile requires CPython 3.12")
    for role, path in (("detector", det), ("recognizer", rec)):
        if not path.is_dir():
            raise RuntimeError(f"Missing {role} model directory")
    os.environ["PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK"] = "True"
    os.environ["HF_HUB_OFFLINE"] = "1"
    sys.addaudithook(deny_network)
    expected = {"paddlepaddle": "3.3.1", "paddleocr": "3.6.0", "paddlex": "3.6.0"}
    try:
        versions = {name: importlib.metadata.version(name) for name in expected}
    except importlib.metadata.PackageNotFoundError as error:
        raise RuntimeError(f"Missing Paddle CPU dependency: {error.name}") from error
    if versions != expected:
        raise RuntimeError("Unexpected Paddle CPU dependencies; use the locked profile")
    from paddleocr import PaddleOCR

    ocr = PaddleOCR(
        text_detection_model_name="PP-OCRv5_mobile_det",
        text_detection_model_dir=str(det.resolve()),
        text_recognition_model_name="latin_PP-OCRv5_mobile_rec",
        text_recognition_model_dir=str(rec.resolve()),
        use_doc_orientation_classify=False,
        use_doc_unwarping=False,
        use_textline_orientation=False,
        device="cpu",
        cpu_threads=4,
        enable_mkldnn=False,
    )
    if ocr is None:
        raise RuntimeError("Paddle CPU initialization failed")
    return ocr, versions


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--det", type=Path, required=True)
    parser.add_argument("--rec", type=Path, required=True)
    args = parser.parse_args()
    try:
        _, versions = initialize(args.det, args.rec)
    except RuntimeError as error:
        parser.exit(1, str(error) + "\n")
    print(
        json.dumps({"status": "initialized", "versions": versions, "device": "cpu", "threads": 4})
    )


if __name__ == "__main__":
    main()
