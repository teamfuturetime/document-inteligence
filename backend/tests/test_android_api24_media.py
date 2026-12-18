"""Simulated ADB media ownership/cleanup controls; never native evidence."""

import importlib.util
import json
from pathlib import Path
from types import SimpleNamespace

import pytest

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location(
    "api24_media", ROOT / "scripts/android_api24_media.py"
)
MEDIA = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MEDIA)
NAME = "issue176-123456789.png"
PNG = b"\x89PNG\r\n\x1a\nsynthetic"


class Device:
    def __init__(self, mode):
        self.mode = mode
        self.files = {"/sdcard/Download/unrelated.png": b"KEEP"}
        self.rows = {99: "/sdcard/Download/unrelated.png"}
        self.directories = set()
        self.calls = []
        self.elapsed = 0
        self.pushed = False
        self.cleaned_ack = False
        self.scanned = False
        self.primary = KeyboardInterrupt("controlled interruption")

    def clock(self):
        return self.elapsed

    def sleep(self, seconds):
        self.elapsed += seconds

    def run(self, args, **kwargs):
        p = args[3:]
        self.calls.append(p)
        code, out = 0, b""
        if p == ["shell", "getprop", "ro.build.version.sdk"]:
            out = b"24\n"
        elif p in (["shell", "ps"], ["exec-out", "ps"]):
            out = b"USER PID PPID NAME\nu0_a78 1234 1 vn.edu.docintel.android\n"
            if self.mode == "abort" and self.scanned:
                out = b"USER PID PPID NAME\n"
        elif p[:5] == ["shell", "run-as", MEDIA.PACKAGE, "ls", "cache"]:
            out = (NAME + "\n").encode()
            if (
                self.mode in {"normal", "malicious-callback"}
                and self.scanned
                and not self.cleaned_ack
            ):
                out = (NAME + ".cleanup\n").encode()
        elif p[:5] == ["exec-out", "run-as", MEDIA.PACKAGE, "cat", "cache/" + NAME]:
            out = PNG
        elif p[:4] == ["exec-out", "run-as", MEDIA.PACKAGE, "cat"]:
            out = b"content://media/external/images/media/" + (
                b"99" if self.mode == "malicious-callback" else b"7"
            )
        elif p[:4] == ["shell", "run-as", MEDIA.PACKAGE, "rm"]:
            self.cleaned_ack = True
        elif p[0] == "push":
            self.files[p[2]] = PNG
            self.pushed = True
            if self.mode == "partial-push":
                self.files[p[2]] = PNG[:3]
                code = 1
        elif p[:3] == ["shell", "am", "broadcast"]:
            self.scanned = True
            destination = next(k for k in self.files if k.endswith("/" + NAME))
            if self.mode != "scan-failure":
                self.rows[7] = destination
            if self.mode == "interrupt":
                raise self.primary
            code = 1 if self.mode in {"scan-failure", "scan-failure-with-row"} else 0
            self.elapsed = 2  # duration ends before a native callback in expiry mode
            if self.mode in {"normal", "malicious-callback", "abort"}:
                self.elapsed = 0
        elif p[:3] == ["shell", "content", "query"]:
            uri = p[p.index("--uri") + 1]
            rows = (
                self.rows
                if uri.endswith("media")
                else {k: v for k, v in self.rows.items() if str(k) == uri.rsplit("/", 1)[-1]}
            )
            out = (
                "\n".join(f"Row: {i} _id={k}, _data={v}" for i, (k, v) in enumerate(rows.items()))
                or "No result found."
            ).encode()
        elif p[:3] == ["shell", "content", "delete"]:
            identifier = int(p[p.index("--uri") + 1].rsplit("/", 1)[-1])
            if "--where" not in p or self.rows.get(identifier, "NOT-OWNED") in p[-1]:
                self.rows.pop(identifier, None)
        elif p[:3] == ["shell", "rm", "-f"]:
            if self.mode != "cleanup-failure":
                self.files.pop(p[-1], None)
        elif p[:2] == ["shell", "mkdir"]:
            self.directories.add(p[-1])
        elif p[:2] == ["shell", "rmdir"]:
            if any(k.startswith(p[-1] + "/") for k in self.files):
                code = 1
            else:
                self.directories.discard(p[-1])
        elif (len(p) == 2 and p[0] == "shell" and p[1].startswith("if [ -e ")) or (
            p[:3] == ["exec-out", "sh", "-c"] and p[3].startswith("if [ -e ")
        ):
            path = p[-1].split()[3]
            out = b"PRESENT\n" if path in self.files or path in self.directories else b"ABSENT\n"
        else:
            raise AssertionError(p)
        return SimpleNamespace(returncode=code, stdout=out, stderr=b"")


def configure(monkeypatch, tmp_path, device):
    monkeypatch.setattr(MEDIA.subprocess, "run", device.run)
    monkeypatch.setattr(MEDIA.time, "monotonic", device.clock)
    monkeypatch.setattr(MEDIA.time, "sleep", device.sleep)
    monkeypatch.setattr(
        "sys.argv",
        [
            "android_api24_media.py",
            "--adb",
            "fake-adb",
            "--serial",
            "emulator-5582",
            "--output",
            str(tmp_path / "packet"),
            "--duration",
            "1",
        ],
    )


@pytest.mark.parametrize("mode", ["scan-failure", "expiry"])
def test_review_negative_controls_remove_seed_without_native_callback(monkeypatch, tmp_path, mode):
    device = Device(mode)
    configure(monkeypatch, tmp_path, device)
    if mode == "scan-failure":
        with pytest.raises(RuntimeError, match="indexing"):
            MEDIA.main()
    else:
        MEDIA.main()
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}
    assert device.rows == {99: "/sdcard/Download/unrelated.png"}
    assert any(p[:3] == ["shell", "rm", "-f"] for p in device.calls)


@pytest.mark.parametrize(
    "mode", ["normal", "abort", "partial-push", "scan-failure-with-row", "interrupt"]
)
def test_failure_expiry_and_process_abort_preserve_unrelated_resources(monkeypatch, tmp_path, mode):
    device = Device(mode)
    configure(monkeypatch, tmp_path, device)
    error = None
    try:
        MEDIA.main()
    except BaseException as failure:
        error = failure
    if mode == "interrupt":
        assert error is device.primary
        assert any(
            frame.name == "run" for frame in __import__("traceback").extract_tb(error.__traceback__)
        )
    elif mode in {"partial-push", "scan-failure-with-row"}:
        assert isinstance(error, RuntimeError)
    else:
        assert error is None
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}
    assert device.rows == {99: "/sdcard/Download/unrelated.png"}
    assert not device.directories
    receipt = json.loads((tmp_path / "packet/media-cleanup.json").read_text())
    assert receipt["verified"] and not receipt["cleanup_errors"]
    if mode == "abort":
        assert receipt["stop_reason"] == "owner-process-exit"


def test_exit_code_zero_is_not_proof_of_file_removal(monkeypatch, tmp_path):
    device = Device("cleanup-failure")
    configure(monkeypatch, tmp_path, device)
    with pytest.raises(RuntimeError, match="Media cleanup failures"):
        MEDIA.main()
    receipt = json.loads((tmp_path / "packet/media-cleanup.json").read_text())
    assert receipt["verified"] is False and receipt["cleanup_errors"]
    assert device.rows == {99: "/sdcard/Download/unrelated.png"}
    assert any(p[:3] == ["shell", "content", "delete"] for p in device.calls)


def test_foreign_callback_cannot_delete_foreign_row(monkeypatch, tmp_path):
    device = Device("malicious-callback")
    configure(monkeypatch, tmp_path, device)
    with pytest.raises(RuntimeError, match="does not identify"):
        MEDIA.main()
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}
    assert device.rows == {99: "/sdcard/Download/unrelated.png"}
    assert not any(
        "/99" in part for p in device.calls if p[:3] == ["shell", "content", "delete"] for part in p
    )


def test_repeated_cleanup_and_reused_id_preserve_new_foreign_row(tmp_path):
    device = Device("expiry")
    packet = tmp_path / "packet"
    packet.mkdir()
    owned = MEDIA.OwnedMedia(
        lambda *args: device.run(["adb", "-s", "emulator-5582", *args]), packet
    )
    path = owned.claim(NAME)
    device.files[path] = PNG
    device.rows[7] = path
    owned.cleanup(NAME, MEDIA.MEDIA + "/7")
    device.rows[7] = "/sdcard/Download/foreign-reused-id.png"
    owned.cleanup(NAME, MEDIA.MEDIA + "/7")
    owned.finish(None)
    assert device.rows[7] == "/sdcard/Download/foreign-reused-id.png"
    assert device.rows[99] == "/sdcard/Download/unrelated.png"


def test_receipt_failure_does_not_skip_verified_cleanup(monkeypatch, tmp_path):
    device = Device("interrupt")
    configure(monkeypatch, tmp_path, device)
    original = Path.write_text

    def write(path, *args, **kwargs):
        if path.name == "media-cleanup.json":
            raise OSError("controlled receipt failure")
        return original(path, *args, **kwargs)

    monkeypatch.setattr(Path, "write_text", write)
    with pytest.raises(KeyboardInterrupt) as error:
        MEDIA.main()
    assert error.value is device.primary and any(
        "receipt-write" in n for n in error.value.__notes__
    )
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"} and not device.directories


def test_preexisting_run_directory_is_never_claimed_or_removed(monkeypatch, tmp_path):
    device = Device("expiry")
    configure(monkeypatch, tmp_path, device)
    monkeypatch.setattr(MEDIA.uuid, "uuid4", lambda: SimpleNamespace(hex="a" * 32))
    path = "/sdcard/Download/issue176-host-" + "a" * 32
    device.directories.add(path)
    device.files[path + "/unrelated.png"] = b"KEEP"
    with pytest.raises(RuntimeError, match="pre-existing"):
        MEDIA.main()
    assert device.files[path + "/unrelated.png"] == b"KEEP"
    assert path in device.directories
    assert not any(p[:2] in [["shell", "rmdir"], ["shell", "rm"]] for p in device.calls)


def test_claim_journal_precedes_partial_push(monkeypatch, tmp_path):
    device = Device("partial-push")
    configure(monkeypatch, tmp_path, device)
    original = device.run

    def run(args, **kwargs):
        if args[3] == "push":
            journal = json.loads((tmp_path / "packet/media-ownership.json").read_text())
            assert journal["fixtures"][NAME]["path"] == args[5]
            assert journal["fixtures"][NAME]["mutation_attempted"] is True
        return original(args, **kwargs)

    monkeypatch.setattr(MEDIA.subprocess, "run", run)
    with pytest.raises(RuntimeError, match="push"):
        MEDIA.main()
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}


def test_row_query_failure_does_not_skip_backing_file_removal(monkeypatch, tmp_path):
    device = Device("expiry")
    configure(monkeypatch, tmp_path, device)
    original = device.run

    def run(args, **kwargs):
        if device.scanned and args[3:6] == ["shell", "content", "query"]:
            return SimpleNamespace(returncode=1, stdout=b"", stderr=b"query failed")
        return original(args, **kwargs)

    monkeypatch.setattr(MEDIA.subprocess, "run", run)
    with pytest.raises(RuntimeError, match="cleanup failures"):
        MEDIA.main()
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}
    assert device.rows[99] == "/sdcard/Download/unrelated.png"
    receipt = json.loads((tmp_path / "packet/media-cleanup.json").read_text())
    assert not receipt["verified"] and receipt["cleanup_errors"]


def test_original_interrupt_preserved_when_cleanup_also_fails(monkeypatch, tmp_path):
    device = Device("interrupt")
    configure(monkeypatch, tmp_path, device)
    original = device.run

    def run(args, **kwargs):
        if args[3:6] == ["shell", "rm", "-f"]:
            return SimpleNamespace(returncode=1, stdout=b"", stderr=b"remove failed")
        return original(args, **kwargs)

    monkeypatch.setattr(MEDIA.subprocess, "run", run)
    with pytest.raises(KeyboardInterrupt) as error:
        MEDIA.main()
    assert error.value is device.primary
    assert any("cleanup" in note for note in error.value.__notes__)
    assert device.rows == {99: "/sdcard/Download/unrelated.png"}


def test_absent_file_does_not_authorize_claiming_a_preexisting_media_row(monkeypatch, tmp_path):
    device = Device("expiry")
    configure(monkeypatch, tmp_path, device)
    monkeypatch.setattr(MEDIA.uuid, "uuid4", lambda: SimpleNamespace(hex="a" * 32))
    stale = "/sdcard/Download/issue176-host-" + "a" * 32 + "/" + NAME
    device.rows[7] = stale
    with pytest.raises(RuntimeError, match="pre-existing media path"):
        MEDIA.main()
    assert device.rows[7] == stale and device.rows[99] == "/sdcard/Download/unrelated.png"
    assert not any(p[0] == "push" for p in device.calls)
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}
    assert not device.directories


def test_cleanup_diagnostics_retain_adb_exit_and_both_output_streams(monkeypatch, tmp_path):
    device = Device("expiry")
    configure(monkeypatch, tmp_path, device)
    original = device.run

    def run(args, **kwargs):
        if args[3:6] == ["shell", "rm", "-f"]:
            return SimpleNamespace(returncode=1, stdout=b"STDOUT DIAG", stderr=b"STDERR DIAG")
        return original(args, **kwargs)

    monkeypatch.setattr(MEDIA.subprocess, "run", run)
    with pytest.raises(RuntimeError, match="cleanup failures") as error:
        MEDIA.main()
    assert all(part in str(error.value) for part in ["exit=1", "STDOUT DIAG", "STDERR DIAG"])
    receipt = json.loads((tmp_path / "packet/media-cleanup.json").read_text())
    assert not receipt["verified"]
    assert all(
        part in str(receipt["cleanup_errors"]) for part in ["exit=1", "STDOUT DIAG", "STDERR DIAG"]
    )


def test_raw_exec_success_code_without_absence_marker_is_rejected(monkeypatch, tmp_path):
    device = Device("expiry")
    configure(monkeypatch, tmp_path, device)
    original = device.run

    def run(args, **kwargs):
        if args[3:6] == ["exec-out", "sh", "-c"]:
            return SimpleNamespace(returncode=0, stdout=b"sh: permission denied", stderr=b"")
        return original(args, **kwargs)

    monkeypatch.setattr(MEDIA.subprocess, "run", run)
    with pytest.raises(RuntimeError, match="ambiguous owned-path verification"):
        MEDIA.main()
    assert not any(p[0] == "push" for p in device.calls)
    assert device.files == {"/sdcard/Download/unrelated.png": b"KEEP"}
    assert device.rows == {99: "/sdcard/Download/unrelated.png"}


def test_owner_observation_does_not_depend_on_shell_exit_status(monkeypatch, tmp_path):
    device = Device("normal")

    def adb(*parts):
        if parts == ("shell", "ps"):
            return SimpleNamespace(returncode=255, stdout=b"USER PID PPID NAME\n", stderr=b"")
        return device.run(["adb", "-s", "emulator-5582", *parts])

    owner = MEDIA.OwnedMedia(adb, tmp_path)
    assert owner.pid() == "1234"
    assert device.calls == [["exec-out", "ps"]]


@pytest.mark.parametrize("output", [b"", b"ps: permission denied\n"])
def test_raw_owner_observation_rejects_missing_process_table(output, tmp_path):
    def adb(*parts):
        return SimpleNamespace(returncode=0, stdout=output, stderr=b"")

    with pytest.raises(RuntimeError, match="process table"):
        MEDIA.OwnedMedia(adb, tmp_path).pid()
