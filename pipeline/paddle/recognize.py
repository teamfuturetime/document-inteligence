"""Read one prepared PNG from stdin and emit only line-level recognition JSON."""

import argparse
import contextlib
import json
import sys
from pathlib import Path

from probe import initialize

MAX_PREPARED_BYTES = 64 * 1024 * 1024


def serialize_result(result):
    texts = result["rec_texts"]
    polygons = result["rec_polys"]
    scores = result.get("rec_scores")
    if scores is None:
        scores = [None] * len(texts)
    if len(texts) != len(polygons) or len(texts) != len(scores):
        raise ValueError("Inconsistent Paddle recognition lengths")
    return [
        {
            "text": text,
            "polygon": [[float(x), float(y)] for x, y in polygon],
            "confidence": None if score is None else float(score),
        }
        for text, polygon, score in zip(texts, polygons, scores, strict=True)
    ]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--det", type=Path, required=True)
    parser.add_argument("--rec", type=Path, required=True)
    args = parser.parse_args()
    data = sys.stdin.buffer.read(MAX_PREPARED_BYTES + 1)
    if not data.startswith(b"\x89PNG\r\n\x1a\n") or len(data) > MAX_PREPARED_BYTES:
        return 3
    # SDK output is suppressed even on failures because raw OCR is private.
    try:
        with contextlib.redirect_stdout(sys.stderr):
            ocr, versions = initialize(args.det, args.rec)
    except Exception:
        return 2
    try:
        with contextlib.redirect_stdout(sys.stderr):
            import cv2
            import numpy as np

            image = cv2.imdecode(np.frombuffer(data, dtype=np.uint8), cv2.IMREAD_COLOR)
            if image is None:
                return 3
            results = list(ocr.predict(image))
        if len(results) != 1:
            return 4
        lines = serialize_result(results[0])
        encoded = json.dumps({"lines": lines, "versions": versions}, allow_nan=False)
    except (KeyError, TypeError, ValueError):
        return 4
    except Exception:
        return 3
    print(encoded)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
