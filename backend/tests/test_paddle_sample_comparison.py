import importlib.util

import pytest

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location(
    "compare_paddle_samples", ROOT / "scripts/compare_paddle_samples.py"
)
assert SPEC and SPEC.loader
comparator = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(comparator)


def rows():
    return [{"sample": f"HD{i:02d}", "status": "missing"} for i in range(1, 11)]


def test_index_accepts_all_requested_samples_in_any_order():
    assert len(comparator.index_receipt({"results": rows()[::-1]})) == 10


@pytest.mark.parametrize("change", ["missing", "duplicate", "unknown"])
def test_index_rejects_incomplete_or_duplicate_sample_ids(change):
    entries = rows()
    if change == "missing":
        entries.pop()
    elif change == "duplicate":
        entries[-1] = entries[0]
    else:
        entries[-1]["sample"] = "HD11"
    with pytest.raises(ValueError, match="exactly once"):
        comparator.index_receipt({"results": entries})
