"""Record local CPU OCR reproduction readiness without downloading artifacts."""

import argparse
import json
import os
from pathlib import Path

from docintel.config import ROOT, Settings
from docintel.evaluation import ocr_preflight as preflight


def run(args):
    checks = []
    checks.append(
        preflight.run_check("source", lambda: preflight.source_identity(ROOT))
    )
    checks.append(preflight.run_check("host", preflight.host_identity))
    checks.append(
        preflight.run_check("corpus", lambda: preflight.corpus_identity(ROOT))
    )
    corpus_check = checks[-1]
    if (
        corpus_check["status"] == "passed"
        and not corpus_check["result"]["integrity_ok"]
    ):
        corpus_check.update(status="failed", error="corpus_integrity")
    paths = {}

    def assets():
        result, verified = preflight.paddle_assets(ROOT, args.models)
        paths.update(verified)
        return result

    checks.append(preflight.run_check("paddle_assets", assets))
    checks.append(
        preflight.run_check(
            "tessdata", lambda: preflight.tessdata_identity(ROOT, args.tessdata)
        )
    )
    checks.append(
        preflight.run_check(
            "tesseract",
            lambda: preflight.tesseract_probe(args.tesseract, args.tessdata),
        )
    )
    if paths:
        checks.append(
            preflight.run_check(
                "paddle_cpu", lambda: preflight.paddle_probe(ROOT, args.python, paths)
            )
        )
    else:
        checks.append(
            {"check": "paddle_cpu", "status": "blocked", "error": "model_assets"}
        )
    source = checks[0].get("result", {})
    corpus = checks[2].get("result", {})
    ready = all(item["status"] == "passed" for item in checks) and source.get(
        "clean", False
    )
    return {
        "report_type": "ocr_reproduction_preflight",
        "ready": ready,
        "full_corpus": corpus.get("complete", False),
        "checks": checks,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--python",
        type=Path,
        default=ROOT
        / "runtime/paddle-cpu/.venv"
        / ("Scripts/python.exe" if os.name == "nt" else "bin/python"),
    )
    parser.add_argument(
        "--models", type=Path, default=ROOT / "runtime/paddle-cpu/models"
    )
    parser.add_argument(
        "--tessdata", type=Path, default=ROOT / "runtime/models/tessdata_fast"
    )
    parser.add_argument("--tesseract", default=Settings().tesseract_executable)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.output.exists():
        parser.error("Output must be new")
    report = run(args)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(report, stream, indent=2, allow_nan=False)
        stream.write("\n")
    print(
        json.dumps(
            {
                "ready": report["ready"],
                "full_corpus": report["full_corpus"],
                "checks": [(x["check"], x["status"]) for x in report["checks"]],
            }
        )
    )
    return 0 if report["ready"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
