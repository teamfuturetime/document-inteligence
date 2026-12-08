"""Real disposable Git histories exercise readiness; no Android/backend acceptance is run."""

import importlib.util
import json
import subprocess
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts/check_android_acceptance.py"
SPEC = importlib.util.spec_from_file_location("android_acceptance", SCRIPT)
checker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(checker)


def git(repository, *args, input=None):
    return subprocess.check_output(
        ["git", "-C", str(repository), *args], text=True, input=input
    ).strip()


def commit(repository, filename, content):
    (repository / filename).write_text(content)
    git(repository, "add", filename)
    git(
        repository,
        "-c",
        "user.name=Acceptance fixture",
        "-c",
        "user.email=acceptance@example.invalid",
        "-c",
        "commit.gpgsign=false",
        "commit",
        "-qm",
        "Synthetic test history",
    )
    return git(repository, "rev-parse", "HEAD")


@pytest.fixture
def history(tmp_path):
    repository = tmp_path / "repository"
    repository.mkdir()
    git(repository, "init", "-q")
    git(
        repository,
        "remote",
        "add",
        "origin",
        "https://github.com/teamfuturetime/document-inteligence.git",
    )
    base = commit(repository, "base.txt", "initial")
    first = commit(repository, "session.java", "session")
    second = commit(repository, "native.kt", "native")
    git(repository, "update-ref", checker.MAIN_REF, second)
    plan = checker.load_plan(checker.DEFAULT_PLAN)
    plan["required_commits"] = [{"pr": 106, "sha": first}, {"pr": 107, "sha": second}]
    plan["required_paths"] = ["session.java", "native.kt"]
    return repository, plan, base


def test_ready_source_is_not_a_native_pass(history):
    repository, plan, _ = history
    report = checker.inspect_source(repository, plan)
    assert report["readiness"] == "READY_TO_TEST"
    assert report["acceptance_status"] == "NOT_RUN"
    assert report["android_executed"] is False
    assert report["model_inference_executed"] is False
    assert report["git_clean"] is True


def test_feature_checkout_does_not_make_main_ready(history):
    repository, plan, base = history
    git(repository, "update-ref", checker.MAIN_REF, base)
    report = checker.inspect_source(repository, plan)
    assert report["readiness"] == "BLOCKED"
    assert "checkout_is_not_subject_main" in report["blockers"]
    assert {d["state"] for d in report["dependency_checks"]} == {"not_on_main"}


def test_same_files_without_reviewed_ancestry_are_not_ready(history):
    repository, plan, _ = history
    tree = git(repository, "rev-parse", "HEAD^{tree}")
    # An unrelated root commit can have identical files but lacks reviewed history.
    result = subprocess.check_output(
        [
            "git",
            "-C",
            str(repository),
            "-c",
            "user.name=Fixture",
            "-c",
            "user.email=fixture@example.invalid",
            "commit-tree",
            tree,
        ],
        input="Unrelated root\n",
        text=True,
    ).strip()
    git(repository, "update-ref", checker.MAIN_REF, result)
    git(repository, "checkout", "-q", "--detach", result)
    assert checker.inspect_source(repository, plan)["readiness"] == "BLOCKED"


def test_dirty_worktree_is_not_ready(history):
    repository, plan, _ = history
    (repository / "session.java").write_text("changed after checkout")
    report = checker.inspect_source(repository, plan)
    assert report["git_clean"] is False
    assert "unclean_or_unreadable_worktree" in report["blockers"]


def test_untracked_input_is_not_silently_ignored(history):
    repository, plan, _ = history
    (repository / "untracked.kt").write_text("unknown source")
    assert checker.inspect_source(repository, plan)["readiness"] == "BLOCKED"


def test_missing_git_object_is_unknown_not_integrated(history):
    repository, plan, _ = history
    plan["required_commits"][0]["sha"] = "0" * 40
    report = checker.inspect_source(repository, plan)
    assert report["dependency_checks"][0]["state"] == "object_unavailable"
    assert report["readiness"] == "BLOCKED"


def test_missing_required_source_blocks_a_reachable_history(history):
    repository, plan, _ = history
    plan["required_paths"].append("missing.kt")
    report = checker.inspect_source(repository, plan)
    assert report["unavailable_paths"] == ["missing.kt"]
    assert report["readiness"] == "BLOCKED"


def test_symlink_tree_entry_is_not_accepted_as_source(history):
    repository, plan, _ = history
    blob = git(repository, "hash-object", "-w", "--stdin", input="session.java")
    git(repository, "update-index", "--add", "--cacheinfo", f"120000,{blob},native.kt")
    git(
        repository,
        "-c",
        "user.name=Fixture",
        "-c",
        "user.email=fixture@example.invalid",
        "-c",
        "commit.gpgsign=false",
        "commit",
        "-qm",
        "Synthetic symlink entry",
    )
    git(repository, "update-ref", checker.MAIN_REF, git(repository, "rev-parse", "HEAD"))
    report = checker.inspect_source(repository, plan)
    assert "native.kt" in report["unavailable_paths"]


@pytest.mark.parametrize(
    "origin",
    [
        "https://github.com/another-owner/document-inteligence.git",
        "https://fixture:never-a-real-secret@github.com/teamfuturetime/document-inteligence.git",
        "https://example.invalid/teamfuturetime/document-inteligence.git",
    ],
)
def test_wrong_or_credential_bearing_origin_is_redacted(history, origin):
    repository, plan, _ = history
    git(repository, "remote", "set-url", "origin", origin)
    report = checker.inspect_source(repository, plan)
    assert "unverified_origin" in report["blockers"]
    assert origin not in json.dumps(report)
    assert "never-a-real-secret" not in json.dumps(report)


def test_missing_main_ref_blocks(history):
    repository, plan, _ = history
    git(repository, "update-ref", "-d", checker.MAIN_REF)
    report = checker.inspect_source(repository, plan)
    assert report["subject_commit"] is None
    assert report["blockers"] == ["main_ref_unavailable"]


def test_nonrepository_is_blocked(tmp_path):
    report = checker.inspect_source(tmp_path, checker.load_plan(checker.DEFAULT_PLAN))
    assert report["blockers"] == ["not_a_worktree"]


@pytest.mark.parametrize(
    "field,value",
    [
        ("required_commits", []),
        ("required_paths", []),
        ("required_paths", ["../private"]),
        ("required_paths", ["/absolute.kt"]),
        ("subject_ref", "refs/heads/feature"),
        ("repository", "another/repository"),
    ],
)
def test_weakened_or_unsafe_plan_is_rejected(tmp_path, field, value):
    plan = checker.read_json(checker.DEFAULT_PLAN)
    plan[field] = value
    path = tmp_path / "plan.json"
    path.write_text(json.dumps(plan))
    with pytest.raises(ValueError):
        checker.load_plan(path)


@pytest.mark.parametrize("blocked", [False, True])
def test_cli_exit_code_and_receipt_are_consistent(history, tmp_path, blocked):
    repository, plan, base = history
    if blocked:
        git(repository, "update-ref", checker.MAIN_REF, base)
    path = tmp_path / "plan.json"
    path.write_text(json.dumps(plan))
    output = tmp_path / "receipt.json"
    result = subprocess.run(
        [
            sys.executable,
            str(SCRIPT),
            "--repository",
            str(repository),
            "--plan",
            str(path),
            "gate",
            "--output",
            str(output),
        ],
        capture_output=True,
        text=True,
    )
    assert result.returncode == (2 if blocked else 0)
    report = json.loads(output.read_text())
    assert report["readiness"] == ("BLOCKED" if blocked else "READY_TO_TEST")
    assert report["acceptance_status"] == "NOT_RUN"


def test_report_refuses_to_overwrite_existing_evidence(tmp_path):
    path = tmp_path / "old.json"
    path.write_text("original evidence")
    with pytest.raises(FileExistsError):
        checker.write_report(path, {"replacement": True})
    assert path.read_text() == "original evidence"
