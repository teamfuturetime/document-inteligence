import hashlib

import pytest

from docintel.evaluation import paddle_decision as decision


def test_receipt_sha_uses_exact_bytes(tmp_path):
    path = tmp_path / "r.json"
    data = b'{"version":"v1"}\n'
    path.write_bytes(data)
    content, digest = decision.read_receipt(path)
    assert content == {"version": "v1"}
    assert digest == hashlib.sha256(data).hexdigest()


@pytest.mark.parametrize("data", [b'{"x":1,"x":2}', b'{"x":NaN}', b"[]"])
def test_rejects_ambiguous_or_non_object_receipts(tmp_path, data):
    path = tmp_path / "r.json"
    path.write_bytes(data)
    with pytest.raises(ValueError):
        decision.read_receipt(path)
