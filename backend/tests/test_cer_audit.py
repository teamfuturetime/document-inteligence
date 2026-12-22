import pytest

from docintel.evaluation import cer_audit as audit


@pytest.mark.parametrize(
    "reference,prediction,expected",
    [
        ("kitten", "sitting", 3),
        ("001", "01", 1),
        ("", "abc", 3),
        ("abc", "", 3),
        ("", "", 0),
        ("A B", "A   B", 0),
        ("abc", "ABC", 3),
    ],
)
def test_independent_distance_oracle(reference, prediction, expected):
    assert audit.edit_distance_oracle(reference, prediction) == expected


def test_edit_oracle_rejects_large_character_grid():
    audit.verify_oracle_budget("a" * 1000, "b" * 1000)
    with pytest.raises(ValueError, match="budget"):
        audit.verify_oracle_budget("a" * 1001, "b" * 1000)
    with pytest.raises(ValueError, match="budget"):
        audit.verify_oracle_budget("", "b" * 4097)
