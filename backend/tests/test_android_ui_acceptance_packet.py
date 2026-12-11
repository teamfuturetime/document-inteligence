"""Synthetic packet-integrity controls, not native UI or OCR acceptance."""

import copy
import hashlib
import importlib.util
from pathlib import Path

import pytest

SPEC = importlib.util.spec_from_file_location(
    "ui_packet",
    Path(__file__).resolve().parents[2] / "scripts/check_ui_acceptance_packet.py",
)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


@pytest.fixture
def packet(tmp_path):
    raw = b"synthetic test receipt\n"
    (tmp_path / "receipt.txt").write_bytes(raw)
    ref = {
        "path": "receipt.txt",
        "sha256": hashlib.sha256(raw).hexdigest(),
        "role": "controlled_provider",
    }
    return {
        "frozen_main": "a" * 40,
        "execution_commit": "b" * 40,
        "production_tree": "c" * 40,
        "cases": [
            {"id": name, "status": "PASS", "evidence": [copy.deepcopy(ref)]}
            for name in sorted(MODULE.CASE_IDS)
        ],
    }


def test_all37_hashes_checked_without_claiming_native_or_review(packet, tmp_path):
    result = MODULE.validate(packet, tmp_path)
    assert result == {
        "result": "COMPLETE_REFERENCES",
        "counts": {"PASS": 37},
        "verified_files": 1,
        "native_correctness_attested": False,
        "reviewer_approval_attested": False,
    }


@pytest.mark.parametrize(
    "mutation",
    [
        "missing",
        "duplicate",
        "extra",
        "bad_status",
        "no_evidence",
        "wrong_hash",
        "bad_role",
        "absolute",
        "escape",
        "missing_file",
        "bad_source",
    ],
)
def test_invalid_packet_rejected(packet, tmp_path, mutation):
    if mutation == "missing":
        packet["cases"].pop()
    elif mutation == "duplicate":
        packet["cases"][-1] = copy.deepcopy(packet["cases"][0])
    elif mutation == "extra":
        packet["cases"].append(copy.deepcopy(packet["cases"][0]))
    elif mutation == "bad_status":
        packet["cases"][0]["status"] = "APPROVED"
    elif mutation == "no_evidence":
        packet["cases"][0]["evidence"] = []
    elif mutation == "wrong_hash":
        packet["cases"][0]["evidence"][0]["sha256"] = "d" * 64
    elif mutation == "bad_role":
        packet["cases"][0]["evidence"][0]["role"] = "human_QA"
    elif mutation == "absolute":
        packet["cases"][0]["evidence"][0]["path"] = str(
            (tmp_path / "receipt.txt").resolve()
        )
    elif mutation == "escape":
        packet["cases"][0]["evidence"][0]["path"] = "../outside.txt"
    elif mutation == "missing_file":
        (tmp_path / "receipt.txt").unlink()
    elif mutation == "bad_source":
        packet["frozen_main"] = "main"
    with pytest.raises((ValueError, OSError)):
        MODULE.validate(packet, tmp_path)


def test_not_run_remains_incomplete_and_no_files_are_modified(packet, tmp_path):
    packet["cases"][0].update(status="NOT_RUN", evidence=[])
    original = copy.deepcopy(packet)
    assert MODULE.validate(packet, tmp_path)["result"] == "INCOMPLETE"
    assert packet == original
    assert (tmp_path / "receipt.txt").read_bytes() == b"synthetic test receipt\n"


def test_artifact_changed_after_recording_is_rejected(packet, tmp_path):
    (tmp_path / "receipt.txt").write_bytes(b"different execution")
    with pytest.raises(ValueError, match="digest mismatch"):
        MODULE.validate(packet, tmp_path)
