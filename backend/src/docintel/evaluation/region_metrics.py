"""Geometry-based selected-region alignment for post-inference OCR diagnostics."""

import unicodedata


def normalize_text(value: str) -> str:
    return " ".join(unicodedata.normalize("NFC", value).split())


def region_text(tokens: list[dict], box: list[int]) -> dict:
    """Use intact tokens/line spans. Flag any boundary-spanning token."""
    left, top, right, bottom = box
    inside = []
    ambiguous = []
    for token in tokens:
        x0, y0, x1, y1 = token["box"]
        if x0 >= right or x1 <= left or y0 >= bottom or y1 <= top:
            continue
        if not (left <= x0 < x1 <= right and top <= y0 < y1 <= bottom):
            ambiguous.append(token["token_id"])
        else:
            inside.append(token)
    inside.sort(key=lambda token: (token["box"][0], token["box"][1], token["token_id"]))
    return {
        "text": normalize_text(" ".join(token["text"] for token in inside)),
        "token_ids": [token["token_id"] for token in inside],
        "ambiguous_token_ids": ambiguous,
        "status": "ambiguous" if ambiguous else "matched" if inside else "missing",
    }


def base_letter(value: str) -> str:
    return (
        "".join(
            char
            for char in unicodedata.normalize("NFD", value)
            if unicodedata.category(char) != "Mn"
        )
        .replace("đ", "d")
        .replace("Đ", "D")
    )


def character_edits(reference: str, prediction: str) -> dict:
    """NFC/space-normalized Levenshtein edits with deterministic alignment."""
    reference, prediction = normalize_text(reference), normalize_text(prediction)
    rows, cols = len(reference) + 1, len(prediction) + 1
    distances = [[0] * cols for _ in range(rows)]
    for i in range(rows):
        distances[i][0] = i
    for j in range(cols):
        distances[0][j] = j
    for i in range(1, rows):
        for j in range(1, cols):
            distances[i][j] = min(
                distances[i - 1][j] + 1,
                distances[i][j - 1] + 1,
                distances[i - 1][j - 1] + (reference[i - 1] != prediction[j - 1]),
            )
    substitutions = deletions = insertions = accent_substitutions = 0
    i, j = len(reference), len(prediction)
    while i or j:
        # Prefer a matching diagonal, then substitution, deletion, insertion.
        if (
            i
            and j
            and distances[i][j] == distances[i - 1][j - 1] + (reference[i - 1] != prediction[j - 1])
        ):
            if reference[i - 1] != prediction[j - 1]:
                substitutions += 1
                accent_substitutions += base_letter(reference[i - 1]) == base_letter(
                    prediction[j - 1]
                )
            i -= 1
            j -= 1
        elif i and distances[i][j] == distances[i - 1][j] + 1:
            deletions += 1
            i -= 1
        else:
            insertions += 1
            j -= 1
    return {
        "reference_characters": len(reference),
        "substitutions": substitutions,
        "deletions": deletions,
        "insertions": insertions,
        "edit_distance": substitutions + deletions + insertions,
        "accent_only_substitutions": accent_substitutions,
    }
