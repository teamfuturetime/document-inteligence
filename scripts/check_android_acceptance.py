"""Offline preparation checks for #121; never builds, runs Android or calls a backend."""

import argparse
import hashlib
import json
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
MAX_JSON_BYTES = 2 * 1024 * 1024


def read_json(path: Path) -> dict:
    if path.stat().st_size > MAX_JSON_BYTES:
        raise ValueError("JSON exceeds the preparation packet budget")
    value = json.loads(path.read_text(encoding="utf-8"))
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
        plan.get("plan_version") != 1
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


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repository", type=Path, default=ROOT)
    parser.add_argument("--plan", type=Path, default=DEFAULT_PLAN)
    subparsers = parser.add_subparsers(dest="command", required=True)
    gate = subparsers.add_parser(
        "gate", help="Inspect local main; never fetch or execute tests"
    )
    gate.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        plan = load_plan(args.plan)
        report = inspect_source(args.repository.resolve(), plan)
        write_report(args.output, report)
    except (OSError, TypeError, ValueError, subprocess.TimeoutExpired) as error:
        parser.exit(1, f"Preparation check failed: {type(error).__name__}\n")
    print(
        f"{report['readiness']}: acceptance NOT_RUN; {len(report['blockers'])} blockers"
    )
    return 0 if report["readiness"] == "READY_TO_TEST" else 2


if __name__ == "__main__":
    raise SystemExit(main())
