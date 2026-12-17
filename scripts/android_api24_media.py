"""Host-side synthetic media seeder for a dedicated API24 emulator (#176).

UiAutomation on API24 cannot execute the setuid run-as binary. This driver uses
the ordinary debug ADB channel, without granting the app storage permissions or
injecting an ActivityResult. Test code still chooses every URI in DocumentsUI.
"""

import argparse
import hashlib
import json
import logging
import re
import signal
import subprocess
import sys
import time
import uuid
from pathlib import Path

PACKAGE = "vn.edu.docintel.android"
NAME = re.compile(r"issue176-\d+\.(png|jpg)")
LOGGER = logging.getLogger(__name__)
MEDIA = "content://media/external/images/media"


class OwnedMedia:
    """Own an exclusive run directory, never a broad Downloads/name prefix."""

    def __init__(self, adb, output):
        self.adb = adb
        self.output = output
        self.directory = "/sdcard/Download/issue176-host-" + uuid.uuid4().hex
        self.directory_created = False
        self.directory_attempted = False
        self.fixtures = {}
        self.owner_pid = None
        self.stop_reason = "duration"

    def require(self, result, message):
        if result.returncode:
            stdout = result.stdout.decode("utf-8", errors="replace")[:4096]
            stderr = result.stderr.decode("utf-8", errors="replace")[:4096]
            raise RuntimeError(
                f"{message}; exit={result.returncode}; stdout={stdout!r}; stderr={stderr!r}"
            )
        return result.stdout

    def exists(self, path):
        # path is generated from UUID + the strict NAME grammar, never user shell text.
        result = self.adb(
            "exec-out",
            "sh",
            "-c",
            f"if [ -e {path} ]; then echo PRESENT; else echo ABSENT; fi",
        )
        value = self.require(result, "cannot verify owned path").strip()
        if value not in {b"PRESENT", b"ABSENT"}:
            raise RuntimeError("ambiguous owned-path verification")
        return value == b"PRESENT"

    def pid(self):
        # API24's shell service has returned 255 with a truncated process table
        # during instrumentation. Read-only raw exec avoids that service; never
        # treat incomplete/error output as proof that the owner exited.
        text = self.require(self.adb("exec-out", "ps"), "cannot observe fixture owner")
        rows = [line.split() for line in text.decode("utf-8").splitlines()]
        if not rows or "PID" not in rows[0] or rows[0][-1] != "NAME":
            raise RuntimeError("invalid owner process table")
        pids = [row[1] for row in rows if len(row) > 1 and row[-1] == PACKAGE]
        if len(pids) > 1 or any(not p.isdecimal() for p in pids):
            raise RuntimeError("ambiguous fixture owner process")
        return pids[0] if pids else None

    def journal(self):
        (self.output / "media-ownership.json").write_text(
            json.dumps(
                {"directory": self.directory, "fixtures": self.fixtures}, indent=2
            )
            + "\n",
            encoding="utf-8",
        )

    def claim(self, name):
        if not NAME.fullmatch(name) or name in self.fixtures:
            raise RuntimeError("invalid or repeated fixture claim")
        pid = self.pid()
        if pid is None or (self.owner_pid is not None and self.owner_pid != pid):
            raise RuntimeError("cannot establish current fixture owner")
        self.owner_pid = pid
        if not self.directory_created:
            if self.exists(self.directory):
                raise RuntimeError("refusing pre-existing run directory")
            self.directory_attempted = True
            self.journal()  # Record intent before the first device mutation.
            self.require(
                self.adb("shell", "mkdir", self.directory), "cannot claim run directory"
            )
            self.directory_created = True
        path = self.directory + "/" + name
        if self.exists(path):
            raise RuntimeError("refusing pre-existing fixture")
        fixture = {
            "path": path,
            "mutation_attempted": True,
            "cleaned": False,
            "row_ids": [],
            "row_paths": {},
        }
        if self.rows(fixture):
            raise RuntimeError("refusing pre-existing media path before push")
        self.fixtures[name] = fixture
        self.journal()  # Includes partial/failed push ownership before adb push starts.
        return path

    def rows(self, fixture):
        result = self.adb(
            "shell", "content", "query", "--uri", MEDIA, "--projection", "_id:_data"
        )
        text = (
            self.require(result, "cannot verify owned media rows")
            .decode("utf-8")
            .strip()
        )
        if text.startswith("No result found"):
            return []
        if not text:
            raise RuntimeError("ambiguous empty MediaStore response")
        aliases = {
            fixture["path"],
            fixture["path"].replace("/sdcard/", "/storage/emulated/0/", 1),
        }
        matches = []
        for line in text.splitlines():
            match = re.fullmatch(r"Row: \d+ _id=(\d+), _data=(.*)", line)
            if match is None:
                raise RuntimeError("cannot establish MediaStore path ownership")
            if match[2] in aliases:
                matches.append(match[1])
                fixture["row_paths"][match[1]] = match[2]
        return matches

    def cleanup(self, name, requested_uri=None):
        fixture = self.fixtures[name]
        if requested_uri is not None:
            rows = self.rows(fixture)
            fixture["row_ids"] = sorted(set(fixture["row_ids"]) | set(rows))
            if requested_uri not in {MEDIA + "/" + r for r in fixture["row_ids"]}:
                raise RuntimeError(
                    "cleanup callback does not identify this owned fixture"
                )
        failures = []

        def attempt(step, action):
            try:
                return action()
            except BaseException as error:
                LOGGER.exception("Fixture cleanup %s failed", step)
                failures.append(f"{step}: {type(error).__name__}: {error}")
                return None

        def remove_rows():
            rows = self.rows(fixture)
            fixture["row_ids"] = sorted(set(fixture["row_ids"]) | set(rows))
            for identifier in rows:
                # Re-check the path inside the deletion itself, so an ID reused
                # between observation/deletion cannot remove another owner's row.
                where = "\"_data='" + fixture["row_paths"][identifier] + "'\""
                self.require(
                    self.adb(
                        "shell",
                        "content",
                        "delete",
                        "--uri",
                        MEDIA + "/" + identifier,
                        "--where",
                        where,
                    ),
                    "owned media row cleanup failed",
                )

        attempt(
            "file-remove",
            lambda: self.require(
                self.adb("shell", "rm", "-f", fixture["path"]),
                "owned backing file cleanup failed",
            ),
        )
        attempt("rows-remove", remove_rows)
        # Observe scanner settling on a missing file, then verify again. This is
        # cleanup observation, not a relaxed native deadline or upload retry.
        attempt("scanner-observation", lambda: time.sleep(0.25))
        attempt("late-rows-remove", remove_rows)

        def verify():
            if self.rows(fixture) or self.exists(fixture["path"]):
                raise RuntimeError("owned media cleanup not verified")

        attempt("absence-verification", verify)
        if failures:
            raise RuntimeError("; ".join(failures))
        fixture["cleaned"] = True
        self.journal()
        (self.output / (name + ".cleanup.json")).write_text(
            json.dumps(
                {
                    "path": fixture["path"],
                    "row_ids": fixture["row_ids"],
                    "file_absent": True,
                    "rows_absent": True,
                }
            )
            + "\n",
            encoding="utf-8",
        )

    def finish(self, primary):
        errors = []

        def attempt(step, action):
            try:
                action()
            except BaseException as error:
                LOGGER.exception("Media cleanup step %s failed", step)
                errors.append((step, error))

        for name in self.fixtures:
            attempt(name, lambda name=name: self.cleanup(name))
        if self.directory_created:
            attempt(
                "directory-remove",
                lambda: self.require(
                    self.adb("shell", "rmdir", self.directory),
                    "owned directory not empty or removable",
                ),
            )
            attempt("directory-verify", lambda: self.verify_directory_absent())
        elif self.directory_attempted:
            attempt("unconfirmed-directory", lambda: self.verify_directory_absent())
        receipt = {
            "directory": self.directory,
            "stop_reason": self.stop_reason,
            "fixtures": self.fixtures,
            "primary_error": {"type": type(primary).__name__, "message": str(primary)}
            if primary is not None
            else None,
            "cleanup_errors": [
                {"step": s, "type": type(e).__name__, "message": str(e)}
                for s, e in errors
            ],
            "verified": not errors,
        }
        attempt(
            "receipt-write",
            lambda: (self.output / "media-cleanup.json").write_text(
                json.dumps(receipt, indent=2) + "\n", encoding="utf-8"
            ),
        )
        if errors:
            details = "; ".join(f"{s}: {type(e).__name__}: {e}" for s, e in errors)
            if primary is not None:
                primary.add_note("Media cleanup failures: " + details)
            else:
                raise RuntimeError("Media cleanup failures: " + details) from errors[0][
                    1
                ]

    def verify_directory_absent(self):
        if self.exists(self.directory):
            raise RuntimeError("owned directory absence not verified")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", type=Path, required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--duration", type=int, default=1800)
    parser.add_argument("--stop-file", type=Path)
    args = parser.parse_args()
    if not args.serial.startswith("emulator-") or args.duration < 1:
        parser.error("a dedicated emulator and positive duration are required")
    args.output.mkdir(parents=True, exist_ok=False)

    def adb(*parts):
        return subprocess.run(
            [str(args.adb), "-s", args.serial, *parts],
            capture_output=True,
            timeout=20,
            check=False,
        )

    sdk = adb("shell", "getprop", "ro.build.version.sdk")
    if sdk.returncode or sdk.stdout.strip() != b"24":
        raise RuntimeError("refusing to seed a device not verified as API24")
    ownership = OwnedMedia(adb, args.output)
    previous_term = signal.getsignal(signal.SIGTERM)

    def terminate(signum, frame):
        raise KeyboardInterrupt("media driver terminated")

    signal.signal(signal.SIGTERM, terminate)
    try:
        run_loop(args, adb, ownership)
    finally:
        primary = sys.exc_info()[1]
        try:
            ownership.finish(primary)
        finally:
            signal.signal(signal.SIGTERM, previous_term)


def run_loop(args, adb, ownership):
    done = set()
    deadline = time.monotonic() + args.duration
    while time.monotonic() < deadline:
        if args.stop_file is not None and args.stop_file.exists():
            ownership.stop_reason = "host-stop-file"
            break
        if (
            ownership.owner_pid is not None
            and any(not x["cleaned"] for x in ownership.fixtures.values())
            and ownership.pid() != ownership.owner_pid
        ):
            ownership.stop_reason = "owner-process-exit"
            break
        listed = adb("shell", "run-as", PACKAGE, "ls", "cache")
        if listed.returncode:
            time.sleep(0.25)
            continue  # App may not yet be installed or be replaced by Gradle.
        for name in listed.stdout.decode("utf-8").splitlines():
            if name.endswith(".tap") and NAME.fullmatch(name.removesuffix(".tap")):
                original = name.removesuffix(".tap")
                if original not in done:
                    raise RuntimeError("tap must refer to a fixture owned by this run")
                raw_request = adb("exec-out", "run-as", PACKAGE, "cat", "cache/" + name)
                request = json.loads(raw_request.stdout)
                if (
                    raw_request.returncode
                    or request.get("package") != "com.android.documentsui"
                ):
                    raise RuntimeError("tap must target actual DocumentsUI")
                x, y = request.get("x"), request.get("y")
                if (
                    type(x) is not int
                    or type(y) is not int
                    or not (0 <= x <= 4000 and 0 <= y <= 4000)
                ):
                    raise RuntimeError("invalid visible tile coordinates")
                window = adb("shell", "dumpsys", "window", "windows")
                focus = [
                    line
                    for line in window.stdout.splitlines()
                    if b"mCurrentFocus=" in line
                ]
                if window.returncode or not any(
                    b"com.android.documentsui" in line for line in focus
                ):
                    raise RuntimeError("refusing touch outside foreground DocumentsUI")
                before = adb("exec-out", "screencap", "-p")
                (args.output / (original + ".before-touch.png")).write_bytes(
                    before.stdout
                )
                touched = adb("shell", "input", "tap", str(x), str(y))
                if touched.returncode:
                    raise RuntimeError("actual system input tap failed")
                # Legacy DocumentsUI exposes the directory RecyclerView as the
                # keyboard focus owner. Explicitly focus/open its visible file;
                # the native test still verifies exact returned bytes and pixels.
                focused = adb("shell", "input", "keyevent", "KEYCODE_DPAD_DOWN")
                opened = adb("shell", "input", "keyevent", "KEYCODE_DPAD_CENTER")
                if focused.returncode or opened.returncode:
                    raise RuntimeError("actual system keyboard open failed")
                (args.output / (original + ".touch.json")).write_text(
                    json.dumps(
                        {
                            "x": x,
                            "y": y,
                            "input": "ADB shell input tap",
                            "keyboard": ["KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_CENTER"],
                            "touch_stdout": touched.stdout.decode(
                                "utf-8", errors="replace"
                            ),
                            "touch_stderr": touched.stderr.decode(
                                "utf-8", errors="replace"
                            ),
                            "package": request["package"],
                            "no_result_injection": True,
                        }
                    )
                    + "\n",
                    encoding="utf-8",
                )
                ack = adb("shell", "run-as", PACKAGE, "rm", "cache/" + name)
                if ack.returncode:
                    raise RuntimeError("could not acknowledge the actual system tap")
                continue
            if name.endswith(".cleanup") and NAME.fullmatch(
                name.removesuffix(".cleanup")
            ):
                original = name.removesuffix(".cleanup")
                if original not in done:
                    raise RuntimeError(
                        "refusing cleanup for media not owned by this run"
                    )
                request = adb("exec-out", "run-as", PACKAGE, "cat", "cache/" + name)
                uri = request.stdout.decode("utf-8").strip()
                if request.returncode or not re.fullmatch(
                    r"content://media/external/images/media/\d+", uri
                ):
                    raise RuntimeError("invalid owned-media cleanup request")
                ownership.cleanup(original, uri)
                ack = adb("shell", "run-as", PACKAGE, "rm", "cache/" + name)
                if ack.returncode:
                    raise RuntimeError("could not acknowledge verified cleanup")
                continue
            if not NAME.fullmatch(name) or name in done:
                continue
            raw = adb("exec-out", "run-as", PACKAGE, "cat", "cache/" + name)
            if raw.returncode:
                raise RuntimeError("could not read the owned pending fixture")
            signature = (
                raw.stdout.startswith(b"\x89PNG\r\n\x1a\n")
                if name.endswith(".png")
                else raw.stdout.startswith(b"\xff\xd8")
            )
            if not signature or len(raw.stdout) > 5 * 1024 * 1024:
                raise RuntimeError("refusing invalid/oversize seed fixture")
            local = args.output / name
            local.write_bytes(raw.stdout)
            backing_path = ownership.claim(name)
            pushed = adb("push", str(local), backing_path)
            if pushed.returncode:
                raise RuntimeError("could not push the owned fixture")
            scanned = adb(
                "shell",
                "am",
                "broadcast",
                "-a",
                "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                "-d",
                "file://" + backing_path,
            )
            if scanned.returncode:
                raise RuntimeError("could not request fixture indexing")
            record = {
                "filename": name,
                "backing_path": backing_path,
                "bytes": len(raw.stdout),
                "sha256": hashlib.sha256(raw.stdout).hexdigest(),
                "serial": args.serial,
                "sdk": 24,
                "classification": "host media preparation; actual picker result remains system UI",
            }
            (args.output / (name + ".json")).write_text(
                json.dumps(record, indent=2) + "\n", encoding="utf-8"
            )
            done.add(name)
        time.sleep(0.25)


if __name__ == "__main__":
    main()
