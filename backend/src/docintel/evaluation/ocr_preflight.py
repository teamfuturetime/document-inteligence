"""Read-only CPU OCR reproducibility preflight."""

import subprocess


def command_output(command, timeout=30, cwd=None):
    result = subprocess.run(
        command,
        cwd=cwd,
        check=True,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )
    return result.stdout.strip()


def source_identity(root):
    sha = command_output(["git", "rev-parse", "HEAD"], cwd=root)
    dirty = bool(
        command_output(["git", "status", "--porcelain", "--untracked-files=normal"], cwd=root)
    )
    return {"git_commit": sha, "clean": not dirty}
