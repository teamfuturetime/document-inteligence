import pytest

from docintel.evaluation import paddle_review_packet as packet


def test_packet_requires_all_and_only_fixed_roles():
    roles = packet.role_filenames()
    assert len(roles) == 9
    assert roles["native-workflow"] == "native-workflow.json"
    packet.check_roles(roles)
    with pytest.raises(ValueError, match="nine receipt roles"):
        packet.check_roles({**roles, "other": "other.json"})
    with pytest.raises(ValueError, match="nine receipt roles"):
        packet.check_roles({})
