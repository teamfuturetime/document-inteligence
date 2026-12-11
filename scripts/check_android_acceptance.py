"""Offline preparation checks for #121; never builds, runs Android or calls a backend."""

import argparse
import hashlib
import json
import math
import os
import re
import subprocess
from datetime import datetime, timezone
from pathlib import Path, PurePosixPath
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_PLAN = ROOT / "docs/testing/android-121-plan.json"
MAIN_REF = "refs/remotes/origin/main"
REPOSITORY = "teamfuturetime/document-inteligence"
SHA = re.compile(r"[0-9a-f]{40}\Z")
SHA256 = re.compile(r"[0-9a-f]{64}\Z")
CASE_IDS = {"B01", "S01", "S02", "S03", "U01", "U02", "U03", "N01", "O01", "P01"}
MAX_JSON_BYTES = 2 * 1024 * 1024


def json_object(pairs: list) -> dict:
    value = {}
    for key, item in pairs:
        if key in value:
            raise ValueError("Duplicate JSON member")
        value[key] = item
    return value


def reject_nonfinite(_value: str) -> None:
    raise ValueError("Non-finite JSON number")


def finite_float(encoded: str) -> float:
    value = float(encoded)
    if not math.isfinite(value):
        raise ValueError("Non-finite JSON number")
    return value


def read_json(path: Path) -> dict:
    if not path.is_file():
        raise ValueError("JSON input must be a regular file")
    with path.open("rb") as stream:
        encoded = stream.read(MAX_JSON_BYTES + 1)
    if len(encoded) > MAX_JSON_BYTES:
        raise ValueError("JSON exceeds the preparation packet budget")
    value = json.loads(
        encoded.decode("utf-8"),
        object_pairs_hook=json_object,
        parse_constant=reject_nonfinite,
        parse_float=finite_float,
    )
    if not isinstance(value, dict):
        raise TypeError("Expected a JSON object")
    return value


def relative_path(value: str) -> bool:
    if not isinstance(value, str) or not value or "\\" in value or "\0" in value:
        return False
    path = PurePosixPath(value)
    return not path.is_absolute() and ".." not in path.parts and ":" not in value


def load_plan(path: Path) -> dict:
    plan = read_json(path)
    if (
        type(plan.get("plan_version")) is not int
        or plan.get("plan_version") != 1
        or plan.get("issue") != 121
        or plan.get("repository") != REPOSITORY
        or plan.get("subject_ref") != MAIN_REF
    ):
        raise ValueError("Plan must describe issue121 on the canonical origin/main")
    commits = plan.get("required_commits")
    if not isinstance(commits, list) or not commits:
        raise ValueError("Plan must require integration commits")
    seen = set()
    for item in commits:
        if (
            not isinstance(item, dict)
            or type(item.get("pr")) is not int
            or item["pr"] <= 0
            or not isinstance(item.get("sha"), str)
            or not SHA.fullmatch(item["sha"])
            or item["pr"] in seen
        ):
            raise ValueError("Invalid or duplicate dependency commit")
        seen.add(item["pr"])
    paths = plan.get("required_paths")
    if not isinstance(paths, list) or not paths or not all(map(relative_path, paths)):
        raise ValueError("Plan must require relative source paths")
    cases = plan.get("cases")
    if not isinstance(cases, list) or len(cases) != len(CASE_IDS):
        raise ValueError("Plan must contain the ten acceptance cases")
    seen_cases = set()
    for case in cases:
        if not isinstance(case, dict) or case.get("id") not in CASE_IDS:
            raise ValueError("Unknown acceptance case")
        if case["id"] in seen_cases:
            raise ValueError("Duplicate acceptance case")
        seen_cases.add(case["id"])
        observations = case.get("required_observations")
        if (
            not isinstance(case.get("evidence_type"), str)
            or not case["evidence_type"].strip()
            or not isinstance(observations, dict)
            or not observations
            or any(type(v) not in (bool, int) for v in observations.values())
        ):
            raise ValueError("Each case needs typed acceptance observations")
    hashes = [plan.get("fixture_png_sha256")]
    models = plan.get("models_sha256")
    if not isinstance(models, dict) or set(models) != {"vie", "eng"}:
        raise ValueError("Both model identities are required")
    hashes.extend(models.values())
    if any(not isinstance(v, str) or not SHA256.fullmatch(v) for v in hashes):
        raise ValueError("Input and model identities must be SHA256 values")
    return plan


def plan_digest(plan: dict) -> str:
    encoded = json.dumps(plan, sort_keys=True, separators=(",", ":")).encode()
    return hashlib.sha256(encoded).hexdigest()


def git(repository: Path, *args: str) -> subprocess.CompletedProcess:
    return subprocess.run(
        [
            "git",
            "--no-optional-locks",
            "-c",
            "core.fsmonitor=false",
            "-C",
            str(repository),
            *args,
        ],
        stdin=subprocess.DEVNULL,
        capture_output=True,
        text=True,
        timeout=15,
        env={**os.environ, "GIT_TERMINAL_PROMPT": "0"},
        check=False,
    )


def canonical_origin(value: str) -> bool:
    value = value.strip()
    if value.startswith("git@github.com:"):
        path = value.removeprefix("git@github.com:")
    else:
        parsed = urlsplit(value)
        if (
            parsed.scheme not in {"https", "ssh"}
            or parsed.hostname != "github.com"
            or parsed.query
            or parsed.fragment
            or parsed.password
            or (parsed.scheme == "https" and parsed.username)
        ):
            return False
        path = parsed.path.lstrip("/")
    return path.rstrip("/").removesuffix(".git").lower() == REPOSITORY


def inspect_source(repository: Path, plan: dict) -> dict:
    report = {
        "report_version": 1,
        "issue": 121,
        "evidence_type": "integration_readiness_only",
        "recorded_at_utc": datetime.now(timezone.utc).isoformat(),
        "repository": REPOSITORY,
        "subject_ref": MAIN_REF,
        "subject_commit": None,
        "checkout_commit": None,
        "git_clean": False,
        "origin_verified": False,
        "plan_sha256": plan_digest(plan),
        "tool_sha256": hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        "dependency_checks": [],
        "unavailable_paths": [],
        "blockers": [],
        "readiness": "BLOCKED",
        "acceptance_status": "NOT_RUN",
        "android_executed": False,
        "model_inference_executed": False,
    }
    blockers = report["blockers"]
    if git(repository, "rev-parse", "--is-inside-work-tree").stdout.strip() != "true":
        blockers.append("not_a_worktree")
        return report
    origin = git(repository, "remote", "get-url", "origin")
    report["origin_verified"] = origin.returncode == 0 and canonical_origin(
        origin.stdout
    )
    if not report["origin_verified"]:
        blockers.append("unverified_origin")
    main = git(
        repository, "rev-parse", "--verify", "--end-of-options", MAIN_REF + "^{commit}"
    )
    if main.returncode != 0:
        blockers.append("main_ref_unavailable")
        return report
    report["subject_commit"] = subject = main.stdout.strip()
    checkout = git(repository, "rev-parse", "--verify", "HEAD^{commit}")
    report["checkout_commit"] = (
        checkout.stdout.strip() if checkout.returncode == 0 else None
    )
    if report["checkout_commit"] != subject:
        blockers.append("checkout_is_not_subject_main")
    status = git(repository, "status", "--porcelain", "--untracked-files=all")
    report["git_clean"] = status.returncode == 0 and not status.stdout
    if not report["git_clean"]:
        blockers.append("unclean_or_unreadable_worktree")
    for dependency in plan["required_commits"]:
        sha = dependency["sha"]
        if git(repository, "cat-file", "-e", sha + "^{commit}").returncode != 0:
            state = "object_unavailable"
        else:
            result = git(repository, "merge-base", "--is-ancestor", sha, subject)
            state = {0: "reachable", 1: "not_on_main"}.get(
                result.returncode, "ancestry_unknown"
            )
        report["dependency_checks"].append({**dependency, "state": state})
        if state != "reachable":
            blockers.append(f"dependency_{dependency['pr']}_{state}")
    for path in plan["required_paths"]:
        result = git(repository, "ls-tree", subject, "--", path)
        fields = result.stdout.split()
        if (
            result.returncode != 0
            or len(fields) < 3
            or fields[:2]
            not in (
                ["100644", "blob"],
                ["100755", "blob"],
            )
        ):
            report["unavailable_paths"].append(path)
    if report["unavailable_paths"]:
        blockers.append("required_source_missing_or_not_regular")
    if not blockers:
        report["readiness"] = "READY_TO_TEST"
    return report


def write_report(path: Path, report: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    # Never overwrite an earlier run or follow an existing destination symlink.
    with path.open("x", encoding="utf-8") as stream:
        stream.write(json.dumps(report, ensure_ascii=False, indent=2) + "\n")


def hash_artifact(root: Path, entry: dict) -> str:
    """Read only a regular file contained in the explicitly supplied artifact root."""
    if (
        not isinstance(entry, dict)
        or not relative_path(entry.get("path"))
        or not isinstance(entry.get("sha256"), str)
        or not SHA256.fullmatch(entry["sha256"])
    ):
        raise ValueError("Artifact needs a relative path and SHA256")
    root = root.resolve(strict=True)
    candidate = root / entry["path"]
    current = candidate
    while current != root:
        if current.is_symlink():
            raise ValueError("Artifact symlinks are not allowed")
        current = current.parent
    resolved = candidate.resolve(strict=True)
    if not resolved.is_relative_to(root) or not resolved.is_file():
        raise ValueError("Artifact must be a regular file under artifact-root")
    digest = hashlib.sha256()
    with resolved.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    actual = digest.hexdigest()
    if actual != entry["sha256"]:
        raise ValueError("Artifact hash mismatch")
    return actual


def validate_packet(
    repository: Path, plan: dict, packet: dict, artifact_root: Path
) -> dict:
    """Validate reported evidence consistency, never certify that measurements are true."""
    if (
        type(packet.get("packet_version")) is not int
        or packet.get("packet_version") != 1
        or packet.get("issue") != 121
        or type(packet.get("preparation_only")) is not bool
        or packet.get("acceptance_status")
        not in {"NOT_RUN", "INCOMPLETE", "EVIDENCE_COMPLETE_REVIEW_REQUIRED"}
    ):
        raise ValueError("Unsupported packet; final acceptance is not a tool decision")
    cases = packet.get("cases")
    if not isinstance(cases, list) or len(cases) != len(CASE_IDS):
        raise ValueError("Packet must contain all ten cases")
    expected = {case["id"]: case for case in plan["cases"]}
    seen = set()
    incomplete = []
    passed = []
    verified = []
    for case in cases:
        if not isinstance(case, dict) or case.get("id") not in CASE_IDS:
            raise ValueError("Unknown packet case")
        identifier = case["id"]
        if identifier in seen:
            raise ValueError("Duplicate packet case")
        seen.add(identifier)
        if case.get("status") not in {"NOT_RUN", "PENDING", "FAIL", "PASS"}:
            raise ValueError("Unknown case status")
        if case["status"] != "PASS":
            incomplete.append(identifier)
            continue
        policy = expected[identifier]
        if case.get("evidence_type") != policy["evidence_type"]:
            raise ValueError("Evidence type does not match the case")
        commands = case.get("command")
        if (
            not isinstance(commands, list)
            or not commands
            or any(not isinstance(c, str) or not c.strip() for c in commands)
        ):
            raise ValueError("PASS requires the actual commands")
        observations = case.get("observations")
        if not isinstance(observations, dict):
            raise TypeError("PASS requires observations")
        for name, value in policy["required_observations"].items():
            actual = observations.get(name)
            if type(actual) is not type(value) or actual != value:
                raise ValueError("PASS observation contradicts acceptance")
        artifacts = case.get("artifacts")
        if not isinstance(artifacts, list) or not artifacts:
            raise ValueError("PASS requires hashed artifacts")
        for artifact in artifacts:
            digest = hash_artifact(artifact_root, artifact)
            verified.append(
                {"case": identifier, "path": artifact["path"], "sha256": digest}
            )
        passed.append(identifier)
    gate = inspect_source(repository, plan)
    blockers = list(gate["blockers"])
    if passed:
        subject = packet.get("subject")
        if (
            packet["preparation_only"]
            or not isinstance(subject, dict)
            or subject.get("ref") != MAIN_REF
            or subject.get("commit") != gate["subject_commit"]
            or subject.get("git_clean") is not True
        ):
            raise ValueError("PASS requires a matching clean main subject")
        environment = packet.get("environment")
        if (
            not isinstance(environment, dict)
            or type(environment.get("android_api")) is not int
            or environment["android_api"] != 36
            or environment.get("models_sha256") != plan["models_sha256"]
            or environment.get("fixture_png_sha256") != plan["fixture_png_sha256"]
            or any(
                not isinstance(environment.get(k), str) or not environment[k].strip()
                for k in ("abi", "jdk", "sdk", "backend_schema", "tesseract")
            )
        ):
            raise ValueError(
                "PASS requires the scoped environment and pinned provenance"
            )
    if incomplete:
        blockers.append("cases_not_passed")
    if packet["preparation_only"]:
        blockers.append("preparation_packet")
    result = "INCOMPLETE" if blockers else "EVIDENCE_COMPLETE_REVIEW_REQUIRED"
    if packet["acceptance_status"] == "EVIDENCE_COMPLETE_REVIEW_REQUIRED" and blockers:
        raise ValueError("Packet claims completeness while blocked or incomplete")
    return {
        "report_version": 1,
        "issue": 121,
        "evidence_type": "packet_consistency_only",
        "packet_sha256": plan_digest(packet),
        "source_gate": gate,
        "validation_status": result,
        "acceptance_decision": "NOT_MADE_BY_TOOL",
        "independent_review": "NOT_VERIFIED_BY_TOOL",
        "passed_case_claims": passed,
        "incomplete_cases": incomplete,
        "verified_artifacts": verified,
        "blockers": blockers,
        "android_executed_by_tool": False,
        "model_inference_executed_by_tool": False,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repository", type=Path, default=ROOT)
    parser.add_argument("--plan", type=Path, default=DEFAULT_PLAN)
    subparsers = parser.add_subparsers(dest="command", required=True)
    gate = subparsers.add_parser(
        "gate", help="Inspect local main; never fetch or execute tests"
    )
    gate.add_argument("--output", type=Path, required=True)
    validate = subparsers.add_parser(
        "validate", help="Check packet consistency and artifact hashes"
    )
    validate.add_argument("packet", type=Path)
    validate.add_argument("--artifact-root", type=Path, required=True)
    validate.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        plan = load_plan(args.plan)
        if args.command == "gate":
            report = inspect_source(args.repository.resolve(), plan)
            status = report["readiness"]
            complete = status == "READY_TO_TEST"
        else:
            report = validate_packet(
                args.repository.resolve(),
                plan,
                read_json(args.packet),
                args.artifact_root,
            )
            status = report["validation_status"]
            complete = status == "EVIDENCE_COMPLETE_REVIEW_REQUIRED"
        write_report(args.output, report)
    except (OSError, TypeError, ValueError, subprocess.TimeoutExpired) as error:
        parser.exit(1, f"Preparation check failed: {type(error).__name__}\n")
    print(f"{status}: no acceptance decision; {len(report['blockers'])} blockers")
    return 0 if complete else 2


if __name__ == "__main__":
    raise SystemExit(main())
