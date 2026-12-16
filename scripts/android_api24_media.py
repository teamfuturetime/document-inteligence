"""Host-side synthetic media seeder for a dedicated API24 emulator (#176).

UiAutomation on API24 cannot execute the setuid run-as binary. This driver uses
the ordinary debug ADB channel, without granting the app storage permissions or
injecting an ActivityResult. Test code still chooses every URI in DocumentsUI.
"""

import argparse
import hashlib
import json
import re
import subprocess
import time
from pathlib import Path

PACKAGE = "vn.edu.docintel.android"
NAME = re.compile(r"issue176-\d+\.(png|jpg)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", type=Path, required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--duration", type=int, default=1800)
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
    done = set()
    deadline = time.monotonic() + args.duration
    while time.monotonic() < deadline:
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
                before = adb(
                    "shell", "content", "query", "--uri", uri, "--projection", "_id"
                )
                if (
                    before.returncode
                    or len(
                        [
                            line
                            for line in before.stdout.splitlines()
                            if line.startswith(b"Row:")
                        ]
                    )
                    != 1
                ):
                    raise RuntimeError(
                        "owned media row must exist exactly once before cleanup"
                    )
                deleted = adb("shell", "content", "delete", "--uri", uri)
                after = adb(
                    "shell", "content", "query", "--uri", uri, "--projection", "_id"
                )
                if (
                    deleted.returncode
                    or after.returncode
                    or b"No result found" not in after.stdout
                ):
                    raise RuntimeError("exact owned media row was not removed")
                removed = adb("shell", "rm", "-f", "/sdcard/Download/" + original)
                if removed.returncode:
                    raise RuntimeError("owned backing file cleanup failed")
                (args.output / (original + ".cleanup.json")).write_text(
                    json.dumps({"uri": uri, "deleted_rows": 1, "file_removed": True})
                    + "\n",
                    encoding="utf-8",
                )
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
            pushed = adb("push", str(local), "/sdcard/Download/" + name)
            if pushed.returncode:
                raise RuntimeError("could not push the owned fixture")
            scanned = adb(
                "shell",
                "am",
                "broadcast",
                "-a",
                "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                "-d",
                "file:///sdcard/Download/" + name,
            )
            if scanned.returncode:
                raise RuntimeError("could not request fixture indexing")
            record = {
                "filename": name,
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
