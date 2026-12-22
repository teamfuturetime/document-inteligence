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
