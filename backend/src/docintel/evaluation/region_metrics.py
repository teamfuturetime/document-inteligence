"""Geometry-based selected-region alignment for post-inference OCR diagnostics."""

import json
import math
import unicodedata
from pathlib import Path

from document_pipeline.paddle_sample_inventory import unique_entries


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


def compare_region(region: dict, predictions: dict) -> dict:
    results = {
        engine: region_text(prediction["tokens"], region["box"])
        for engine, prediction in predictions.items()
    }
    scorable = all(result["status"] != "ambiguous" for result in results.values())
    if scorable:
        for result in results.values():
            result["edits"] = character_edits(region["text"], result["text"])
    return {
        "region_id": region["region_id"],
        "reference": region["text"],
        "source_box": region["box"],
        "paired_scorable": scorable,
        "engines": results,
    }


def summarize_regions(rows: list[dict]) -> dict:
    paired = [row for row in rows if row["paired_scorable"]]
    summary = {
        "annotated_regions": len(rows),
        "paired_regions": len(paired),
        "ambiguous_regions": len(rows) - len(paired),
    }
    for engine in ("paddleocr", "tesseract"):
        edits = [row["engines"][engine]["edits"] for row in paired]
        keys = (
            "reference_characters",
            "substitutions",
            "deletions",
            "insertions",
            "edit_distance",
            "accent_only_substitutions",
        )
        metrics = {key: sum(item[key] for item in edits) for key in keys}
        denominator = metrics["reference_characters"]
        metrics["cer"] = metrics["edit_distance"] / denominator if denominator else None
        metrics["missing_regions"] = sum(
            row["engines"][engine]["status"] == "missing" for row in paired
        )
        summary[engine] = metrics
    return summary


MAX_RECEIPT_BYTES = 8 * 1024 * 1024


def load_native_receipt(path: Path) -> tuple[bytes, dict]:
    with path.open("rb") as stream:
        data = stream.read(MAX_RECEIPT_BYTES + 1)
    if len(data) > MAX_RECEIPT_BYTES:
        raise ValueError("Native receipt exceeds byte budget")

    def reject_constant(value):
        raise ValueError(f"Invalid JSON constant: {value}")

    receipt = json.loads(data, object_pairs_hook=unique_entries, parse_constant=reject_constant)
    if not isinstance(receipt, dict):
        raise ValueError("Native receipt must be a JSON object")
    return data, receipt


def validate_source_tokens(tokens: list[dict], width: int, height: int) -> None:
    seen = set()
    for token in tokens:
        identifier = token["token_id"]
        box = token["box"]
        if not isinstance(identifier, str) or not identifier or identifier in seen:
            raise ValueError("Invalid or duplicate source token ID")
        seen.add(identifier)
        if len(box) != 4 or any(
            type(coordinate) not in (int, float) or not math.isfinite(coordinate)
            for coordinate in box
        ):
            raise ValueError("Invalid source token coordinates")
        x0, y0, x1, y1 = box
        if not (0 <= x0 < x1 <= width and 0 <= y0 < y1 <= height):
            raise ValueError("Source token outside image frame")
        if not isinstance(token["text"], str) or not token["text"].strip():
            raise ValueError("Invalid source token text")


def summarize_sample_regions(records: list[dict], rows: list[dict]) -> dict:
    """Preserve the requested annotation denominator even when a pair fails."""
    result = {}
    for record in records:
        sample = record["sample_id"]
        observed = [row for row in rows if row["sample"] == sample]
        summary = summarize_regions(observed)
        requested = len(record["regions"])
        result[sample] = {
            "requested_regions": requested,
            "unavailable_regions": requested - len(observed),
            **summary,
        }
    return result


def paired_region_outcomes(rows: list[dict]) -> dict:
    """Identify lower edit-distance regions so reviewers can inspect disagreements."""
    outcomes = {key: [] for key in ("paddle_better", "tesseract_better", "equal", "ambiguous")}
    for row in rows:
        identity = {"sample": row["sample"], "region_id": row["region_id"]}
        if not row["paired_scorable"]:
            outcomes["ambiguous"].append(identity)
            continue
        paddle = row["engines"]["paddleocr"]["edits"]["edit_distance"]
        tesseract = row["engines"]["tesseract"]["edits"]["edit_distance"]
        category = (
            "equal"
            if paddle == tesseract
            else "paddle_better"
            if paddle < tesseract
            else "tesseract_better"
        )
        outcomes[category].append(
            {**identity, "paddle_edits": paddle, "tesseract_edits": tesseract}
        )
    return outcomes
