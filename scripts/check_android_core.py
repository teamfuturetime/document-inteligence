"""Compile/test the Java session core on a host JVM; never an Android APK or emulator run."""

import argparse
import hashlib
import json
import platform
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def run(output: Path) -> dict:
    tools = {name: shutil.which(name) for name in ("java", "javac")}
    if not all(tools.values()):
        raise RuntimeError(
            "JDK java and javac must be installed; no skipped/fallback tests"
        )
    source_root = ROOT / "android/app/src"
    sources = sorted(source_root.glob("main/java/org/docintel/client/*.java"))
    tests = sorted(source_root.glob("test/java/org/docintel/client/*Test.java"))
    if not sources or not tests:
        raise RuntimeError("Missing session core sources or executable JVM tests")
    if output.exists():
        raise FileExistsError("Use a new report path; do not overwrite evidence")
    checks = []
    with tempfile.TemporaryDirectory(prefix="docintel-android-jvm-") as directory:
        subprocess.run(
            [
                tools["javac"],
                "--release",
                "8",
                "-Xlint:all,-options",
                "-Werror",
                "-d",
                directory,
            ]
            + [str(path) for path in sources + tests],
            cwd=ROOT,
            check=True,
        )
        for test in tests:
            name = "org.docintel.client." + test.stem
            subprocess.run(
                [tools["java"], "-ea", "-cp", directory, name], cwd=ROOT, check=True
            )
            checks.append(name)
    report = {
        "issue": 96,
        "evidence_type": "host_jvm_with_connection_doubles",
        "android_apk_built": False,
        "emulator_executed": False,
        "native_ocr_executed": False,
        "source_commit": subprocess.check_output(
            ["git", "rev-parse", "HEAD"], cwd=ROOT, text=True
        ).strip(),
        "tracked_dirty": bool(
            subprocess.check_output(
                ["git", "status", "--porcelain", "--untracked-files=no"], cwd=ROOT
            )
        ),
        "source_sha256": {
            str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest()
            for p in sources + tests
        },
        "platform": platform.platform(),
        "javac": subprocess.check_output(
            [tools["javac"], "-version"], text=True, stderr=subprocess.STDOUT
        ).strip(),
        "compiled_release": 8,
        "passed_test_classes": checks,
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    report = run(args.output)
    print(
        f"Host JVM PASS: {len(report['passed_test_classes'])} test classes; Android/emulator pending"
    )


if __name__ == "__main__":
    main()
