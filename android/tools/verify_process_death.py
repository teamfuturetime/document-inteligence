"""Opt-in process-death acceptance for an explicitly named disposable API36/API24 AVD.

Install this branch's debug and androidTest APKs first. The loopback native fixture
must use the disposable runtime supplied below. No production credentials are read.
"""

import argparse
import hashlib
import json
import sqlite3
import subprocess
import time
from pathlib import Path

PACKAGE = "vn.edu.docintel.android"
PROBE = f"{PACKAGE}.test/{PACKAGE}.acceptance.AcceptanceTestRunner"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", type=Path, required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb-port", type=int, default=5037)
    parser.add_argument("--avd", required=True)
    parser.add_argument("--expected-api", type=int, choices=(24, 36), default=36)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    adb = [str(args.adb), "-P", str(args.adb_port), "-s", args.serial]

    def command(*parts: str, timeout: int = 15) -> str:
        return subprocess.check_output(
            [*adb, *parts], text=True, timeout=timeout, stderr=subprocess.STDOUT
        ).strip()

    if not args.serial.startswith("emulator-"):
        raise ValueError("Physical devices are outside this probe's scope")
    if command("emu", "avd", "name").splitlines()[0] != args.avd:
        raise ValueError(
            "AVD identity differs from the explicitly selected disposable AVD"
        )
    if "ranchu" not in command("shell", "getprop", "ro.hardware"):
        raise ValueError("Dedicated Android emulator required")
    actual_api = command("shell", "getprop", "ro.build.version.sdk")
    if actual_api != str(args.expected_api):
        raise ValueError("Actual API differs from the explicitly expected API")
    database = args.runtime.resolve() / "documents.sqlite3"
    if not database.is_file():
        raise FileNotFoundError("Start the disposable native fixture before this probe")

    def snapshot(document_id: str) -> dict:
        # Read-only direct evidence, separate from the app's authenticated backend path.
        with sqlite3.connect(database.as_uri() + "?mode=ro", uri=True) as connection:
            counts = {
                table: connection.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
                for table in ("documents", "runs", "revisions", "events")
            }
            rows = {
                table: sorted(
                    connection.execute(
                        "SELECT * FROM revisions WHERE run_id IN "
                        "(SELECT run_id FROM runs WHERE document_id=?)"
                        if table == "revisions"
                        else f"SELECT * FROM {table} WHERE document_id=?",
                        (document_id,),
                    ).fetchall(),
                    key=repr,
                )
                for table in counts
            }
        encoded = json.dumps(rows, sort_keys=True, default=repr).encode()
        return {
            "counts": counts,
            "document_state_sha256": hashlib.sha256(encoded).hexdigest(),
        }

    command("shell", "am", "force-stop", PACKAGE)
    command(
        "shell",
        "run-as",
        PACKAGE,
        "rm",
        "-f",
        "cache/issue100-process-death.json",
        "cache/issue100-process-death-verified.json",
    )
    process = subprocess.Popen(
        [
            *adb,
            "shell",
            "am",
            "instrument",
            "-w",
            "-e",
            "expected_api",
            str(args.expected_api),
            "-e",
            "stage",
            "prepare",
            PROBE,
        ],
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
    )
    try:
        deadline = time.monotonic() + 120
        prepared = None
        while time.monotonic() < deadline and process.poll() is None:
            try:
                value = command(
                    "shell",
                    "run-as",
                    PACKAGE,
                    "cat",
                    "cache/issue100-process-death.json",
                )
                prepared = json.loads(value)
                if prepared.get("stage") == "READY":
                    break
            except (subprocess.CalledProcessError, json.JSONDecodeError):
                pass
            time.sleep(0.5)
        if prepared is None or prepared.get("stage") != "READY":
            if process.poll() is not None:
                output, _ = process.communicate(timeout=5)
                raise RuntimeError("Prepare runner exited before READY: " + output)
            raise RuntimeError(
                "Native upload and unsaved RAM draft did not reach READY"
            )
        previous_pid = str(prepared["pid"])
        if command("shell", "pidof", PACKAGE) != previous_pid:
            raise RuntimeError("Prepared process identity changed before force-stop")
        before = snapshot(prepared["document_id"])
        command("shell", "am", "force-stop", PACKAGE)
        killed_output, _ = process.communicate(timeout=15)
        # The first runner is intentionally terminated. Its death is not a JUnit pass.
        output = command(
            "shell",
            "am",
            "instrument",
            "-w",
            "-e",
            "expected_api",
            str(args.expected_api),
            "-e",
            "stage",
            "verify",
            "-e",
            "previous_pid",
            previous_pid,
            PROBE,
            timeout=30,
        )
        if "stage=VERIFIED" not in output:
            raise RuntimeError(
                "Fresh-process instrumentation did not verify cleared state"
            )
        verified = json.loads(
            command(
                "shell",
                "run-as",
                PACKAGE,
                "cat",
                "cache/issue100-process-death-verified.json",
            )
        )
        if verified["pid"] == prepared["pid"]:
            raise RuntimeError("The process was not replaced")
        time.sleep(2)
        after = snapshot(prepared["document_id"])
        if before != after:
            raise RuntimeError(
                "Process restart changed documents/runs/revisions/history"
            )
        repo = Path(__file__).resolve().parents[2]
        receipt = {
            "evidence_type": "automated_host_force_stop_and_native_process_probe",
            "source_commit": subprocess.check_output(
                ["git", "rev-parse", "HEAD"], cwd=repo, text=True
            ).strip(),
            "tracked_dirty": bool(
                subprocess.check_output(
                    ["git", "status", "--porcelain", "--untracked-files=no"],
                    cwd=repo,
                    text=True,
                )
            ),
            "avd": args.avd,
            "api": int(actual_api),
            "expected_api": args.expected_api,
            "prepared": prepared,
            "verified": verified,
            "before": before,
            "after": after,
            "no_write_replay": True,
            "prepare_runner_intentionally_killed": True,
            "prepare_runner_reported_death": "Process crashed" in killed_output,
            "server_session_revocation_claim": False,
            "human_manual_qa": False,
        }
        args.evidence.parent.mkdir(parents=True, exist_ok=True)
        args.evidence.write_text(json.dumps(receipt, indent=2) + "\n")
        print(
            "PASS: new process, RAM cleared, backend state unchanged; receipt:",
            args.evidence,
        )
    finally:
        command("shell", "am", "force-stop", PACKAGE)
        if process.poll() is None:
            process.terminate()
            process.communicate(timeout=15)


if __name__ == "__main__":
    main()
