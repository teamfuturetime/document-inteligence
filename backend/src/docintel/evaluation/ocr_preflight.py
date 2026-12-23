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


def host_identity():
    import os
    import platform
    import sys

    return {
        "os": platform.system(),
        "release": platform.release(),
        "architecture": platform.machine(),
        "logical_cpus": os.cpu_count(),
        "backend_python": platform.python_version(),
        "implementation": sys.implementation.name,
    }


def paddle_assets(root, models):
    from document_pipeline.paddle_assets import file_sha256, read_model_manifest, verify_model_files

    manifest = root / "pipeline/paddle/models.json"
    model = read_model_manifest(manifest)
    paths = verify_model_files(models, model)
    return {
        "manifest_sha256": file_sha256(manifest),
        "lock_sha256": file_sha256(root / "pipeline/paddle/requirements-windows-x64.lock"),
        "models": {
            role: {
                "id": model["models"][role]["id"],
                "revision": model["models"][role]["revision"],
                "bytes": sum(
                    (path / name).stat().st_size for name in model["models"][role]["files"]
                ),
            }
            for role, path in paths.items()
        },
    }, paths
