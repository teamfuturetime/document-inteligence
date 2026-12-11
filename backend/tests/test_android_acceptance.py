"""Real disposable Git histories exercise readiness; no Android/backend acceptance is run."""

import copy
import hashlib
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
    result = subprocess.run(
        ["git", "-C", str(repository), *args],
        text=True,
        input=input,
        capture_output=True,
        timeout=15,
        check=False,
    )
    assert result.returncode == 0, (
        f"Disposable Git fixture command {args[0]} failed ({result.returncode}): {result.stderr}"
    )
    return result.stdout.strip()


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


@pytest.mark.parametrize(
    "encoded",
    [
        b'{"status":"FAIL","status":"PASS"}',
        b'{"case":{"counter":0,"counter":1}}',
        b'{"counter":NaN}',
        b'{"counter":Infinity}',
        b'{"counter":-Infinity}',
        b'{"counter":"\xff"}',
    ],
)
def test_ambiguous_or_nonstandard_json_is_rejected(tmp_path, encoded):
    path = tmp_path / "ambiguous.json"
    path.write_bytes(encoded)
    with pytest.raises(ValueError):
        checker.read_json(path)


@pytest.mark.parametrize(
    "encoded",
    [
        '{"extra_metadata":1e9999}',
        '{"extra_metadata":-1e9999}',
        '{"extra_metadata":{"values":[1E+9999]}}',
        '{"extra_metadata":{"values":[-1E+9999]}}',
    ],
)
def test_exponent_overflow_in_metadata_is_rejected(tmp_path, encoded):
    path = tmp_path / "overflow.json"
    path.write_text(encoded)
    with pytest.raises(ValueError, match="Non-finite JSON number"):
        checker.read_json(path)


def test_finite_numbers_and_exact_integer_metadata_remain_supported(tmp_path):
    path = tmp_path / "finite.json"
    path.write_text(
        '{"extra_metadata":[1e308,-1e308,1.25,-0.0,1e-9999],"counter":9007199254740993}'
    )
    value = checker.read_json(path)
    assert value["extra_metadata"] == [1e308, -1e308, 1.25, -0.0, 0.0]
    assert type(value["counter"]) is int
    assert value["counter"] == 9007199254740993
    json.dumps(value, allow_nan=False)


def test_json_budget_limits_bytes_read(tmp_path, monkeypatch):
    path = tmp_path / "large.json"
    path.write_text('{"padding":"' + "x" * 100 + '"}')
    monkeypatch.setattr(checker, "MAX_JSON_BYTES", 32)
    with pytest.raises(ValueError):
        checker.read_json(path)


def test_json_directory_is_rejected_before_read(tmp_path):
    with pytest.raises(ValueError):
        checker.read_json(tmp_path)


@pytest.fixture
def evidence(history, tmp_path):
    """Synthetic files only exercise the validator; they are never native evidence."""
    repository, plan, _ = history
    packet = checker.read_json(
        SCRIPT.parents[1] / "docs/testing/templates/android-121-evidence.json"
    )
    root = tmp_path / "artifacts"
    root.mkdir()
    packet.update(preparation_only=False, acceptance_status="EVIDENCE_COMPLETE_REVIEW_REQUIRED")
    packet["subject"].update(commit=git(repository, "rev-parse", "HEAD"), git_clean=True)
    packet["environment"].update(
        android_api=36,
        abi="synthetic-abi",
        jdk="fixture",
        sdk="fixture",
        backend_schema="fixture",
        tesseract="fixture",
        models_sha256=plan["models_sha256"],
        fixture_png_sha256=plan["fixture_png_sha256"],
    )
    for case, policy in zip(packet["cases"], plan["cases"], strict=True):
        path = root / f"{case['id']}.txt"
        path.write_text("Synthetic validator input; no Android test executed.\n")
        case.update(
            status="PASS",
            evidence_type=policy["evidence_type"],
            command=["synthetic validator fixture; never executed by tool"],
            artifacts=[
                {"path": path.name, "sha256": hashlib.sha256(path.read_bytes()).hexdigest()}
            ],
            observations=copy.deepcopy(policy["required_observations"]),
        )
    return repository, plan, packet, root


def test_complete_consistency_is_not_acceptance_or_review(evidence):
    repository, plan, packet, root = evidence
    result = checker.validate_packet(repository, plan, packet, root)
    assert result["validation_status"] == "EVIDENCE_COMPLETE_REVIEW_REQUIRED"
    assert result["acceptance_decision"] == "NOT_MADE_BY_TOOL"
    assert result["independent_review"] == "NOT_VERIFIED_BY_TOOL"
    assert result["android_executed_by_tool"] is False
    assert len(result["verified_artifacts"]) == 10


def test_unfilled_template_stays_incomplete(history, tmp_path):
    repository, plan, _ = history
    packet = checker.read_json(
        SCRIPT.parents[1] / "docs/testing/templates/android-121-evidence.json"
    )
    result = checker.validate_packet(repository, plan, packet, tmp_path)
    assert result["validation_status"] == "INCOMPLETE"
    assert len(result["incomplete_cases"]) == 10
    assert result["passed_case_claims"] == []


@pytest.mark.parametrize("status", ["NOT_RUN", "PENDING", "FAIL"])
def test_nonpassing_case_cannot_claim_complete(evidence, status):
    repository, plan, packet, root = evidence
    packet["cases"][0]["status"] = status
    with pytest.raises(ValueError):
        checker.validate_packet(repository, plan, packet, root)
    packet["acceptance_status"] = "INCOMPLETE"
    result = checker.validate_packet(repository, plan, packet, root)
    assert result["validation_status"] == "INCOMPLETE"
    assert result["incomplete_cases"] == ["B01"]


@pytest.mark.parametrize(
    "change",
    ["source", "dirty", "ancestry", "preparation", "environment", "model", "fixture", "api"],
)
def test_false_complete_provenance_is_rejected(evidence, change):
    repository, plan, packet, root = evidence
    if change == "source":
        packet["subject"]["commit"] = "0" * 40
    elif change == "dirty":
        (repository / "unknown.kt").write_text("uncommitted")
    elif change == "ancestry":
        plan["required_commits"][0]["sha"] = "0" * 40
    elif change == "preparation":
        packet["preparation_only"] = True
    elif change == "environment":
        packet["environment"]["jdk"] = ""
    elif change == "model":
        packet["environment"]["models_sha256"] = {"eng": "0" * 64}
    elif change == "fixture":
        packet["environment"]["fixture_png_sha256"] = "0" * 64
    else:
        packet["environment"]["android_api"] = True
    with pytest.raises(ValueError):
        checker.validate_packet(repository, plan, packet, root)


@pytest.mark.parametrize(
    "change",
    [
        "mock",
        "empty_commands",
        "empty_artifacts",
        "missing_observation",
        "bool_counter",
        "replay",
        "server_revocation",
        "duplicate_case",
        "missing_case",
        "final_pass",
    ],
)
def test_false_complete_case_is_rejected(evidence, change):
    repository, plan, packet, root = evidence
    first = packet["cases"][0]
    if change == "mock":
        first["evidence_type"] = "mock_only"
    elif change == "empty_commands":
        first["command"] = []
    elif change == "empty_artifacts":
        first["artifacts"] = []
    elif change == "missing_observation":
        first["observations"].pop("debug_build")
    elif change == "bool_counter":
        packet["cases"][6]["observations"]["post_count_before_explicit_retry"] = True
    elif change == "replay":
        packet["cases"][6]["observations"]["automatic_replays"] = 1
    elif change == "server_revocation":
        packet["cases"][9]["observations"]["server_session_revocation_claim"] = True
    elif change == "duplicate_case":
        packet["cases"][1]["id"] = "B01"
    elif change == "missing_case":
        packet["cases"].pop()
    else:
        packet["acceptance_status"] = "PASS"
    with pytest.raises(ValueError):
        checker.validate_packet(repository, plan, packet, root)


@pytest.mark.parametrize(
    "change", ["tamper", "missing", "traversal", "absolute", "symlink", "directory"]
)
def test_invalid_artifact_cannot_support_pass(evidence, change):
    repository, plan, packet, root = evidence
    entry = packet["cases"][0]["artifacts"][0]
    path = root / entry["path"]
    if change == "tamper":
        path.write_text("modified after receipt")
    elif change == "missing":
        path.unlink()
    elif change == "traversal":
        entry["path"] = "../outside.txt"
    elif change == "absolute":
        entry["path"] = str(path)
    elif change == "symlink":
        path.unlink()
        path.symlink_to(root / "S01.txt")
    else:
        path.unlink()
        path.mkdir()
    with pytest.raises((ValueError, OSError)):
        checker.validate_packet(repository, plan, packet, root)


@pytest.mark.parametrize("change", ["no_cases", "duplicate", "no_observations", "model_hash"])
def test_plan_cannot_drop_packet_requirements(tmp_path, change):
    plan = checker.read_json(checker.DEFAULT_PLAN)
    if change == "no_cases":
        plan["cases"] = []
    elif change == "duplicate":
        plan["cases"][1]["id"] = "B01"
    elif change == "no_observations":
        plan["cases"][0]["required_observations"] = {}
    else:
        plan["models_sha256"]["eng"] = "not-a-hash"
    path = tmp_path / "bad-plan.json"
    path.write_text(json.dumps(plan))
    with pytest.raises(ValueError):
        checker.load_plan(path)


@pytest.mark.parametrize(
    "mode,expected_exit", [("complete", 0), ("incomplete", 2), ("tampered", 1)]
)
def test_packet_cli_distinguishes_consistent_incomplete_and_invalid(
    evidence, tmp_path, mode, expected_exit
):
    repository, plan, packet, root = evidence
    if mode == "incomplete":
        packet["cases"][0]["status"] = "NOT_RUN"
        packet["acceptance_status"] = "INCOMPLETE"
    elif mode == "tampered":
        (root / "B01.txt").write_text("changed evidence")
    plan_path = tmp_path / "plan.json"
    plan_path.write_text(json.dumps(plan))
    packet_path = tmp_path / "packet.json"
    packet_path.write_text(json.dumps(packet))
    output = tmp_path / "validation.json"
    result = subprocess.run(
        [
            sys.executable,
            str(SCRIPT),
            "--repository",
            str(repository),
            "--plan",
            str(plan_path),
            "validate",
            str(packet_path),
            "--artifact-root",
            str(root),
            "--output",
            str(output),
        ],
        capture_output=True,
        text=True,
    )
    assert result.returncode == expected_exit
    assert output.exists() is (mode != "tampered")
    if output.exists():
        assert checker.read_json(output)["acceptance_decision"] == "NOT_MADE_BY_TOOL"
    assert "changed evidence" not in result.stderr
