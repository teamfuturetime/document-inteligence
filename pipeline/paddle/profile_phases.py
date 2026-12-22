"""Profile an experimental persistent Paddle CPU model outside the product worker."""

import argparse
import contextlib
import json
import sys
from pathlib import Path

from output import serialize_result
from phase_input import load_prepared
from phase_timing import measure_phase, profile_images
from probe import initialize


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--prepared", type=Path, required=True)
    parser.add_argument("--det", type=Path, required=True)
    parser.add_argument("--rec", type=Path, required=True)
    parser.add_argument("--rounds", type=int, default=3)
    args = parser.parse_args()
    try:
        inputs = load_prepared(args.prepared)
        with contextlib.redirect_stdout(sys.stderr):
            (ocr, versions), initialization = measure_phase(initialize, args.det, args.rec)
            import cv2
            import numpy as np

            def decode(data):
                image = cv2.imdecode(np.frombuffer(data, dtype=np.uint8), cv2.IMREAD_COLOR)
                if image is None:
                    raise ValueError("Prepared PNG decode failed")
                return image

            def infer(image):
                results = list(ocr.predict(image))
                if len(results) != 1:
                    raise ValueError("Unexpected OCR output")
                return len(serialize_result(results[0]))

            observations = profile_images(inputs, decode, infer, args.rounds)
        print(
            json.dumps(
                {
                    "engine": "paddleocr",
                    "versions": versions,
                    "device": "cpu",
                    "threads": 4,
                    "initialization": initialization,
                    "observations": observations,
                },
                allow_nan=False,
            )
        )
        return 0
    except Exception:
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
