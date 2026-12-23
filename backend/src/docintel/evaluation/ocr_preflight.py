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
    if not isinstance(model, dict) or not isinstance(model.get("models"), dict):
        raise ValueError("Invalid Paddle model manifest")
    entries = model["models"]
    if set(entries) != {"det", "rec"} or any(
        not isinstance(entry, dict)
        or not isinstance(entry.get("id"), str)
        or not isinstance(entry.get("revision"), str)
        or not isinstance(entry.get("files"), dict)
        or not entry["files"]
        for entry in entries.values()
    ):
        raise ValueError("Invalid Paddle model manifest entries")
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


def tessdata_identity(root, tessdata):
    import json

    from document_pipeline.paddle_assets import file_sha256

    lock = root / "pipeline/src/document_pipeline/resources/tessdata-lock.json"
    manifest = json.loads(lock.read_bytes())
    models = {}
    for language, expected in manifest["models"].items():
        path = tessdata / f"{language}.traineddata"
        if not path.is_file() or file_sha256(path) != expected:
            raise ValueError(f"Tesseract model invalid: {language}")
        models[language] = {"sha256": expected, "bytes": path.stat().st_size}
    return {"revision": manifest["revision"], "lock_sha256": file_sha256(lock), "models": models}


def tesseract_probe(executable, tessdata):
    version = command_output([str(executable), "--version"]).splitlines()[0]
    if not version.startswith(("tesseract 5.", "tesseract v5.")):
        raise ValueError("Unsupported Tesseract version")
    languages = command_output(
        [str(executable), "--tessdata-dir", str(tessdata), "--list-langs"]
    ).splitlines()
    if not {"vie", "eng"} <= set(languages):
        raise ValueError("Required Tesseract languages unavailable")
    return {"version": version, "languages": ["eng", "vie"]}


def corpus_identity(root):
    from document_pipeline.paddle_assets import file_sha256
    from document_pipeline.paddle_sample_inventory import inventory, read_manifest

    dataset = root / "data/gemini-invoices"
    registered = read_manifest(dataset)["sha256"]
    statuses = {sample: status for sample, status, _ in inventory(dataset)}
    verified = sum(status == "verified" for status in statuses.values())
    integrity_ok = verified > 0 and all(
        status == "verified" or (status == "missing" and f"images/{sample}.png" not in registered)
        for sample, status in statuses.items()
    )
    return {
        "manifest_sha256": file_sha256(dataset / "manifest.json"),
        "statuses": statuses,
        "verified": verified,
        "integrity_ok": integrity_ok,
        "complete": all(x == "verified" for x in statuses.values()),
    }


def paddle_probe(root, python, paths):
    import json

    if not python.is_file():
        raise ValueError("Missing Paddle interpreter")
    output = command_output(
        [
            str(python),
            str(root / "pipeline/paddle/probe.py"),
            "--det",
            str(paths["det"]),
            "--rec",
            str(paths["rec"]),
        ],
        timeout=90,
    )
    result = json.loads(output.splitlines()[-1])
    expected = {"paddlepaddle": "3.3.1", "paddleocr": "3.6.0", "paddlex": "3.6.0"}
    if (
        result.get("status") != "initialized"
        or result.get("versions") != expected
        or result.get("device") != "cpu"
        or result.get("threads") != 4
    ):
        raise ValueError("Paddle CPU probe identity mismatch")
    return result


def run_check(name, operation):
    try:
        return {"check": name, "status": "passed", "result": operation()}
    except subprocess.TimeoutExpired:
        return {"check": name, "status": "failed", "error": "timeout"}
    except (
        ValueError,
        OSError,
        subprocess.CalledProcessError,
        KeyError,
        IndexError,
        TypeError,
        AttributeError,
    ) as error:
        return {"check": name, "status": "failed", "error": type(error).__name__}
