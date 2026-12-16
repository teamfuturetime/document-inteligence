"""Host firewall orchestration controls; simulated ADB, never native/real-device evidence."""

import importlib.util
import json
import subprocess
from pathlib import Path
from types import SimpleNamespace

import pytest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "api24_runner", ROOT / "android/tools/run_api24_recovery.py"
)
assert SPEC and SPEC.loader
RUNNER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(RUNNER)


class AdbDouble:
    def __init__(self, *, api="24", invalid_rule=False, reported_tests=2):
        self.api = api
        self.invalid_rule = invalid_rule
        self.reported_tests = reported_tests
        self.calls = []
        self.root = False
        self.rule = None
        self.stage = 0
        self.returncode = None
        self.identifier = "a93bbad9-7d48-40dd-8357-8019010d447a"
        self.ack = None
        self.baseline = "-P OUTPUT ACCEPT\n-A OUTPUT -j existing_owner_rule"

    def output(self, args, **kwargs):
        parts = args[3:]
        self.calls.append(parts)
        if parts == ["emu", "avd", "name"]:
            return "owned-avd\nOK\n"
        if parts == ["shell", "getprop", "ro.build.version.sdk"]:
            return self.api
        if parts == ["shell", "getprop", "ro.hardware"]:
            return "ranchu"
        if parts == ["shell", "getprop", "sys.boot_completed"]:
            return "1"
        if parts == ["shell", "dumpsys", "package", RUNNER.PACKAGE]:
            return "userId=10062"
        if parts == ["shell", "id", "-u"]:
            return "0" if self.root else "2000"
        if parts == ["root"]:
            self.root = True
        elif parts == ["unroot"]:
            self.root = False
        elif parts[:3] == ["shell", "iptables", "-S"]:
            if self.rule is None:
                return self.baseline
            return (
                self.baseline
                + "\n"
                + (
                    "-A OUTPUT invalid_rule"
                    if self.invalid_rule
                    else "-A OUTPUT " + " ".join(self.rule)
                )
            )
        elif parts[:3] == ["shell", "iptables", "-I"]:
            self.rule = parts[5:]
        elif parts[:3] == ["shell", "iptables", "-D"]:
            assert parts[4:] == self.rule
            self.rule = None
        elif parts[0] == "push":
            self.ack = json.loads(Path(parts[1]).read_text())
        elif parts[:2] == ["shell", "mv"]:
            assert self.ack["verified"] is True
            self.stage += 1
        elif parts[:2] in [
            ["shell", "rm"],
            ["shell", "chmod"],
            ["shell", "run-as"],
            ["shell", "am"],
        ]:
            pass
        elif parts != ["wait-for-device"]:
            raise AssertionError(parts)
        return ""

    def read(self, args, **kwargs):
        assert args[3:5] == ["shell", "cat"]
        return SimpleNamespace(
            returncode=0,
            stdout=json.dumps(
                {"id": self.identifier, "stage": "block" if self.stage == 0 else "restore"}
            ),
        )

    def start(self, args, *, stdout, **kwargs):
        assert "expected_api" in args and "24" in args
        stdout.write(f"OK ({self.reported_tests} tests)\n")
        stdout.flush()
        return self

    def poll(self):
        if self.stage == 2:
            self.returncode = 0
        return self.returncode

    def terminate(self):
        self.returncode = -15

    def wait(self, **kwargs):
        return self.returncode


def configure(monkeypatch, tmp_path, double, *, serial="emulator-5586"):
    monkeypatch.setattr(RUNNER.subprocess, "check_output", double.output)
    monkeypatch.setattr(RUNNER.subprocess, "run", double.read)
    monkeypatch.setattr(RUNNER.subprocess, "Popen", double.start)
    monkeypatch.setattr(RUNNER.time, "sleep", lambda _: None)
    monkeypatch.setattr(
        "sys.argv",
        [
            "run_api24_recovery.py",
            "--adb",
            "fake-adb",
            "--serial",
            serial,
            "--avd",
            "owned-avd",
            "--evidence",
            str(tmp_path / "packet"),
            "--expected-tests",
            "2",
        ],
    )


def test_physical_device_rejected_before_any_adb_call(monkeypatch, tmp_path):
    double = AdbDouble()
    configure(monkeypatch, tmp_path, double, serial="physical-device")
    with pytest.raises(ValueError, match="Physical"):
        RUNNER.main()
    assert double.calls == []


def test_wrong_api_rejected_before_root_or_firewall_mutation(monkeypatch, tmp_path):
    double = AdbDouble(api="36")
    configure(monkeypatch, tmp_path, double)
    with pytest.raises(ValueError, match="actual API24"):
        RUNNER.main()
    assert ["root"] not in double.calls
    assert double.rule is None


def test_two_phase_control_restores_firewall_and_adbd_identity(monkeypatch, tmp_path):
    double = AdbDouble()
    configure(monkeypatch, tmp_path, double)
    RUNNER.main()
    assert double.rule is None and not double.root
    receipt = json.loads((tmp_path / "packet/network-controls.json").read_text())
    assert [event["stage"] for event in receipt["events"]] == ["block", "restore"]
    assert receipt["firewall_restored"] is True
    assert receipt["instrumentation_exit"] == 0
    assert ["shell", "iptables", "-F"] not in double.calls


def test_failed_rule_verification_removes_owned_rule_and_restores_root(monkeypatch, tmp_path):
    double = AdbDouble(invalid_rule=True)
    configure(monkeypatch, tmp_path, double)
    with pytest.raises(RuntimeError, match="not installed"):
        RUNNER.main()
    assert double.rule is None and not double.root
    receipt = json.loads((tmp_path / "packet/network-controls.json").read_text())
    assert receipt["firewall_restored"] is True
    assert receipt["events"] == []
    assert receipt["instrumentation_exit"] == -15


def test_zero_tests_cannot_be_reported_as_success(monkeypatch, tmp_path):
    double = AdbDouble(reported_tests=0)
    configure(monkeypatch, tmp_path, double)
    with pytest.raises(RuntimeError, match="Instrumentation failed"):
        RUNNER.main()
    assert double.rule is None and not double.root
    receipt = json.loads((tmp_path / "packet/network-controls.json").read_text())
    assert receipt["junit_success"] is False


class ShutdownFaultAdb(AdbDouble):
    """Fail after installing a rule; no emulator firewall is modified."""

    def __init__(self, failure):
        super().__init__(invalid_rule=True)
        self.failure = failure
        self.shutdown_calls = []

    def output(self, args, **kwargs):
        parts = args[3:]
        if parts == ["shell", "am", "force-stop", RUNNER.PACKAGE]:
            self.shutdown_calls.append("force-stop")
            if self.failure == "force-stop":
                raise RuntimeError("injected force-stop failure")
        if parts == ["unroot"] and self.failure == "unroot":
            raise RuntimeError("injected unroot failure")
        if parts[:3] == ["shell", "iptables", "-D"] and self.failure == "delete":
            self.calls.append(parts)
            raise RuntimeError("injected delete failure")
        return super().output(args, **kwargs)

    def terminate(self):
        self.shutdown_calls.append("terminate")
        if self.failure == "terminate":
            raise RuntimeError("injected terminate failure")
        # Remain alive until wait or kill, as a real subprocess may do.

    def kill(self):
        self.shutdown_calls.append("kill")
        if self.failure == "kill":
            raise RuntimeError("injected kill failure")
        self.returncode = -9

    def wait(self, **kwargs):
        self.shutdown_calls.append("wait")
        if self.returncode is None:
            if self.failure in {"wait", "kill"}:
                raise subprocess.TimeoutExpired("fake-adb", kwargs["timeout"])
            self.returncode = -15
        return self.returncode


@pytest.mark.parametrize("failure", ["force-stop", "terminate", "wait", "kill"])
def test_shutdown_failure_still_rolls_back_and_preserves_original_error(
    monkeypatch, tmp_path, failure
):
    double = ShutdownFaultAdb(failure)
    configure(monkeypatch, tmp_path, double)
    with pytest.raises(RuntimeError, match="not installed") as error:
        RUNNER.main()
    assert double.rule is None and not double.root
    assert "terminate" in double.shutdown_calls
    if failure in {"wait", "kill"}:
        assert "kill" in double.shutdown_calls
    receipt = json.loads((tmp_path / "packet/network-controls.json").read_text())
    assert receipt["firewall_restored"] is True
    assert receipt["adbd_identity_restored"] is True
    assert receipt["cleanup_errors"]
    assert receipt["primary_error"]["type"] == "RuntimeError"
    assert "not installed" in receipt["primary_error"]["message"]
    assert any("cleanup" in note.lower() for note in error.value.__notes__)


@pytest.mark.parametrize("failure", ["delete", "unroot"])
def test_rollback_failure_does_not_skip_other_restoration_or_receipt(
    monkeypatch, tmp_path, failure
):
    double = ShutdownFaultAdb(failure)
    configure(monkeypatch, tmp_path, double)
    with pytest.raises(RuntimeError, match="not installed"):
        RUNNER.main()
    receipt = json.loads((tmp_path / "packet/network-controls.json").read_text())
    assert any(parts[:3] == ["shell", "iptables", "-D"] for parts in double.calls)
    assert receipt["cleanup_errors"]
    assert receipt["firewall_restored"] is (failure != "delete")
    assert receipt["adbd_identity_restored"] is (failure != "unroot")
    assert double.root is (failure == "unroot")


def test_receipt_write_failure_does_not_prevent_rollback(monkeypatch, tmp_path):
    double = ShutdownFaultAdb("force-stop")
    configure(monkeypatch, tmp_path, double)
    original_write = Path.write_text

    def write(path, *args, **kwargs):
        if path.name == "network-controls.json":
            raise OSError("injected receipt write failure")
        return original_write(path, *args, **kwargs)

    monkeypatch.setattr(Path, "write_text", write)
    with pytest.raises(RuntimeError, match="not installed") as error:
        RUNNER.main()
    assert double.rule is None and not double.root
    assert any("receipt" in note.lower() for note in error.value.__notes__)


@pytest.mark.parametrize("failure", ["unroot", "receipt-write"])
def test_successful_instrumentation_cannot_hide_cleanup_failure(monkeypatch, tmp_path, failure):
    double = AdbDouble()
    configure(monkeypatch, tmp_path, double)
    original_output = double.output
    original_write = Path.write_text

    def output(args, **kwargs):
        if failure == "unroot" and args[3:] == ["unroot"]:
            raise RuntimeError("injected unroot failure")
        return original_output(args, **kwargs)

    def write(path, *args, **kwargs):
        if failure == "receipt-write" and path.name == "network-controls.json":
            raise OSError("injected receipt write failure")
        return original_write(path, *args, **kwargs)

    monkeypatch.setattr(RUNNER.subprocess, "check_output", output)
    monkeypatch.setattr(Path, "write_text", write)
    with pytest.raises(RuntimeError, match="Cleanup failures"):
        RUNNER.main()
    assert double.rule is None
    if failure == "unroot":
        receipt = json.loads((tmp_path / "packet/network-controls.json").read_text())
        assert receipt["primary_error"] is None
        assert receipt["junit_success"] is True
        assert receipt["adbd_identity_restored"] is False
    else:
        assert double.root is False
