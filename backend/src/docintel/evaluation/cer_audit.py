"""Verify selected-region accuracy from frozen native tokens and annotations."""

from docintel.evaluation.region_metrics import normalize_text


def edit_distance_oracle(reference: str, prediction: str) -> int:
    reference, prediction = normalize_text(reference), normalize_text(prediction)
    previous = list(range(len(prediction) + 1))
    for i, reference_char in enumerate(reference, 1):
        current = [i]
        for j, prediction_char in enumerate(prediction, 1):
            current.append(
                min(
                    previous[j] + 1,
                    current[-1] + 1,
                    previous[j - 1] + (reference_char != prediction_char),
                )
            )
        previous = current
    return previous[-1]


def verify_oracle_budget(reference: str, prediction: str) -> None:
    # Selected regions are short labels/single lines; cap the DP work before allocation.
    if (
        len(reference) > 4096
        or len(prediction) > 4096
        or len(reference) * len(prediction) > 1_000_000
    ):
        raise ValueError("Region edit oracle exceeds character budget")
