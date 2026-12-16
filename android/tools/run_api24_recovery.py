"""Run scoped API24 instrumentation; control only its app UID -> synthetic loopback backend.

The API36 tests keep their original connectivity controls. This runner requires an
explicit disposable AVD, validates SDK/hardware/UID, and restores its own firewall
rule and adbd identity. It never enables SELinux permissive mode.
"""

import argparse
import hashlib
import json
import logging
import re
import subprocess
import sys
import time
import uuid
from pathlib import Path

LOGGER = logging.getLogger(__name__)
PACKAGE = "vn.edu.docintel.android"
PROBE = f"{PACKAGE}.test/{PACKAGE}.acceptance.AcceptanceTestRunner"
PREFIX = "vn.edu.docintel.android."
CLASSES = [
    "session.BackendProbeTest",
    "session.NativeLogoutCancellationTest",
    "session.NativeSessionProofTest",
    "session.NativeStaleUnauthorizedTest",
    "session.SessionGatewayTest",
    "session.SessionJsonTest",
    "upload.NativeKnownDocumentRecoveryTest",
    "upload.NativeLateOwnerAcknowledgementTest",
    "upload.NativeLostAcknowledgementTest",
    "upload.NativePreUploadOfflineTest",
    "upload.NativeUploadDeadlineTest",
    "upload.NativeUploadProofTest",
    "upload.ProductHttpTest",
    "upload.ProductJsonTest",
    "upload.UploadInputCancellationTest",
    "upload.UploadInputTest",
    "upload.UploadViewModelTest",
    "acceptance.DedicatedEmulatorGateTest",
]


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", type=Path, required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--avd", required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--expected-tests", type=int, default=48)
    parser.add_argument(
        "--classes", default=",".join(PREFIX + item for item in CLASSES)
    )
    args = parser.parse_args()
    adb = [str(args.adb), "-s", args.serial]

    def command(*parts: str, timeout: int = 15) -> str:
        return subprocess.check_output(
            [*adb, *parts], text=True, stderr=subprocess.STDOUT, timeout=timeout
        ).strip()

    if not re.fullmatch(r"emulator-\d+", args.serial):
        raise ValueError("Physical devices are outside this runner")
    if command("emu", "avd", "name").splitlines()[0] != args.avd:
        raise ValueError(
            "AVD identity does not match the explicitly selected disposable AVD"
        )
    if command("shell", "getprop", "ro.build.version.sdk") != "24":
        raise ValueError("This runner requires actual API24")
    if "ranchu" not in command("shell", "getprop", "ro.hardware"):
        raise ValueError("Dedicated ranchu emulator required")
    if command("shell", "getprop", "sys.boot_completed") != "1":
        raise ValueError("AVD is not booted")
    if args.expected_tests <= 0:
        raise ValueError("Expected test count must be positive")
    classes = args.classes.split(",")
    if not classes or any(
        not re.fullmatch(r"vn\.edu\.docintel\.android\.[\w.]+", c) for c in classes
    ):
        raise ValueError("Only explicit app instrumentation classes are accepted")
    match = re.search(r"userId=(\d+)", command("shell", "dumpsys", "package", PACKAGE))
    if not match or int(match[1]) < 10_000:
        raise ValueError("Cannot establish app UID")
    uid = match[1]
    args.evidence.mkdir(parents=True, exist_ok=False)
    cache = f"/data/data/{PACKAGE}/cache"
    request_path = f"{cache}/issue175-network-request.json"
    ack_path = f"{cache}/issue175-network-ack.json"
    originally_root = command("shell", "id", "-u") == "0"
    active: tuple[str, list[str], str] | None = None
    process = None
    events = []
    started = time.monotonic()
    baseline = None
    output = ""

    def snapshot() -> str:
        text = command("shell", "iptables", "-S", "OUTPUT")
        if not text.startswith("-P OUTPUT "):
            raise RuntimeError("Cannot snapshot the OUTPUT chain")
        return text

    try:
        if not originally_root:
            command("root")
            command("wait-for-device", timeout=30)
        if command("shell", "id", "-u") != "0":
            raise RuntimeError("Disposable AOSP root adbd required")
        baseline = snapshot()
        command("shell", "run-as", PACKAGE, "mkdir", "-p", "cache")
        command("shell", "rm", "-f", request_path, ack_path, ack_path + ".tmp")
        with (args.evidence / "instrumentation.log").open("w") as log:
            process = subprocess.Popen(
                [
                    *adb,
                    "shell",
                    "am",
                    "instrument",
                    "-w",
                    "-r",
                    "-e",
                    "expected_api",
                    "24",
                    "-e",
                    "class",
                    args.classes,
                    PROBE,
                ],
                stdout=log,
                stderr=subprocess.STDOUT,
                text=True,
            )
            seen = set()
            while process.poll() is None:
                if time.monotonic() - started > 600:
                    raise TimeoutError(
                        "Instrumentation exceeded the bounded host window"
                    )
                read = subprocess.run(
                    [*adb, "shell", "cat", request_path],
                    capture_output=True,
                    check=False,
                    text=True,
                    timeout=15,
                )
                if read.returncode != 0:
                    time.sleep(0.1)
                    continue
                request = json.loads(read.stdout)
                identifier, stage = request["id"], request["stage"]
                if str(uuid.UUID(identifier)) != identifier or stage not in {
                    "block",
                    "restore",
                }:
                    raise ValueError("Invalid control request")
                if (identifier, stage) in seen:
                    time.sleep(0.1)
                    continue
                marker = "d175-" + identifier
                rule = [
                    "-d",
                    "10.0.2.2/32",
                    "-p",
                    "tcp",
                    "--dport",
                    "18098",
                    "-m",
                    "owner",
                    "--uid-owner",
                    uid,
                    "-m",
                    "comment",
                    "--comment",
                    marker,
                    "-j",
                    "REJECT",
                ]
                if stage == "block":
                    before = snapshot()
                    if active or marker in before:
                        raise RuntimeError(
                            "Overlapping or pre-existing owned firewall rule"
                        )
                    active = (identifier, rule, before)
                    command("shell", "iptables", "-I", "OUTPUT", "1", *rule)
                    owned = [line for line in snapshot().splitlines() if marker in line]
                    if (
                        len(owned) != 1
                        or f"--uid-owner {uid}" not in owned[0]
                        or "--dport 18098" not in owned[0]
                    ):
                        raise RuntimeError("Owned UID/backend-port rule not installed")
                else:
                    if active is None or active[0] != identifier:
                        raise RuntimeError(
                            "Restore request does not match active control"
                        )
                    command("shell", "iptables", "-D", "OUTPUT", *active[1])
                    if snapshot() != active[2]:
                        raise RuntimeError(
                            "Firewall did not return to its exact pre-control state"
                        )
                    active = None
                ack = {"id": identifier, "stage": stage, "verified": True}
                ack_local = args.evidence / "ack.json"
                ack_local.write_text(json.dumps(ack) + "\n")
                command("push", str(ack_local), ack_path + ".tmp")
                command("shell", "chmod", "644", ack_path + ".tmp")
                command("shell", "mv", ack_path + ".tmp", ack_path)
                seen.add((identifier, stage))
                events.append(
                    {
                        **ack,
                        "seconds": round(time.monotonic() - started, 3),
                        "uid": int(uid),
                    }
                )
            process.wait(timeout=15)
        output = (args.evidence / "instrumentation.log").read_text()
        passed = re.search(r"OK \((\d+) tests\)", output)
        if (
            process.returncode != 0
            or "FAILURES!!!" in output
            or "INSTRUMENTATION_STATUS_CODE: -3" in output
            or "INSTRUMENTATION_STATUS_CODE: -4" in output
            or not passed
            or int(passed[1]) != args.expected_tests
        ):
            raise RuntimeError("Instrumentation failed; retain its complete log")
    finally:
        primary_error = sys.exc_info()[1]
        cleanup_errors = []

        def attempt(step, action):
            # Each owned cleanup must still be tried if a previous step fails,
            # including interruption during cleanup. Preserve the original error.
            try:
                return action()
            except BaseException as error:
                LOGGER.exception("Cleanup step %s failed", step)
                cleanup_errors.append((step, error))
                return None

        if process is not None:
            running = attempt("process-poll", process.poll)
            if running is None:
                attempt(
                    "force-stop", lambda: command("shell", "am", "force-stop", PACKAGE)
                )
                attempt("terminate", process.terminate)
                attempt("wait", lambda: process.wait(timeout=15))
                if attempt("process-poll-after-wait", process.poll) is None:
                    attempt("kill", process.kill)
                    attempt("reap", lambda: process.wait(timeout=15))
                if attempt("process-poll-final", process.poll) is None:
                    cleanup_errors.append(
                        (
                            "process-still-running",
                            RuntimeError("Host process exit not verified"),
                        )
                    )
        if active is not None:
            attempt(
                "firewall-delete",
                lambda: command("shell", "iptables", "-D", "OUTPUT", *active[1]),
            )
        final_firewall = attempt("firewall-snapshot", snapshot)
        restored = baseline is not None and final_firewall == baseline
        if not restored:
            cleanup_errors.append(
                (
                    "firewall-verification",
                    RuntimeError("Firewall restoration not verified"),
                )
            )
        if not originally_root:
            attempt("unroot", lambda: command("unroot"))
            attempt("wait-for-device", lambda: command("wait-for-device", timeout=30))
        final_identity = attempt("adbd-identity", lambda: command("shell", "id", "-u"))
        identity_restored = final_identity == ("0" if originally_root else "2000")
        if not identity_restored:
            cleanup_errors.append(
                (
                    "adbd-verification",
                    RuntimeError("adbd identity restoration not verified"),
                )
            )
        receipt = {
            "api": 24,
            "avd": args.avd,
            "serial": args.serial,
            "uid": int(uid),
            "events": events,
            "firewall_restored": restored,
            "adbd_identity_restored": identity_restored,
            "baseline_sha256": hashlib.sha256((baseline or "").encode()).hexdigest(),
            "expected_tests": args.expected_tests,
            "junit_success": bool(
                re.search(r"OK \(" + str(args.expected_tests) + r" tests\)", output)
            )
            and "FAILURES!!!" not in output,
            "instrumentation_exit": process.returncode if process is not None else None,
            "primary_error": {
                "type": type(primary_error).__name__,
                "message": str(primary_error),
            }
            if primary_error is not None
            else None,
            "cleanup_errors": [
                {"step": step, "type": type(error).__name__, "message": str(error)}
                for step, error in cleanup_errors
            ],
            "seconds": round(time.monotonic() - started, 3),
        }
        attempt(
            "receipt-write",
            lambda: (args.evidence / "network-controls.json").write_text(
                json.dumps(receipt, indent=2) + "\n"
            ),
        )
        if cleanup_errors:
            details = "; ".join(
                f"{step}: {type(error).__name__}: {error}"
                for step, error in cleanup_errors
            )
            if primary_error is not None:
                primary_error.add_note("Cleanup failures: " + details)
            else:
                raise RuntimeError("Cleanup failures: " + details) from cleanup_errors[
                    0
                ][1]
    print(re.search(r"OK \(\d+ tests\)", output)[0])


if __name__ == "__main__":
    main()
