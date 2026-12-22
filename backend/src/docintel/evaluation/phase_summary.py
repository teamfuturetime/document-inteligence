"""Verify phase observations against the prepared corpus before aggregating."""

import math


def finite_duration(value):
    return type(value) in (int, float) and math.isfinite(value) and value >= 0


def validate_observations(result, manifest, rounds):
    expected = {
        (index, row["sample"]): (row["input_sha256"], row["prepared_sha256"])
        for index in range(rounds + 1)
        for row in manifest["records"]
        if row["status"] == "prepared"
    }
    indexed = {}
    for row in result["observations"]:
        key = (row["round"], row["sample"])
        if key in indexed or expected.get(key) != (row["input_sha256"], row["prepared_sha256"]):
            raise ValueError("Duplicate or unexpected phase observation")
        if row["phase"] != ("first" if row["round"] == 0 else "repeat"):
            raise ValueError("Incorrect phase classification")
        if result["engine"] == "paddleocr":
            durations = [
                row[stage][clock]
                for stage in ("decode", "recognition")
                for clock in ("wall_seconds", "cpu_seconds")
            ]
            span_count = row["line_count"]
        else:
            durations = [row["request_wall_seconds"]]
            span_count = row["word_count"]
        if (
            not all(finite_duration(value) for value in durations)
            or type(span_count) is not int
            or span_count < 0
        ):
            raise ValueError("Invalid phase measurement")
        indexed[key] = row
    if set(indexed) != set(expected):
        raise ValueError("Incomplete phase observations")
    return indexed


def summarize_phases(paddle, tesseract, manifest, rounds):
    from statistics import mean

    left = validate_observations(paddle, manifest, rounds)
    right = validate_observations(tesseract, manifest, rounds)
    if not left or set(left) != set(right):
        raise ValueError("No comparable prepared observations")
    if not all(
        finite_duration(paddle["initialization"][key]) for key in ("wall_seconds", "cpu_seconds")
    ):
        raise ValueError("Invalid initialization phase measurement")
    if not finite_duration(tesseract["probe_wall_seconds"]):
        raise ValueError("Invalid Tesseract probe measurement")
    result = {
        "sample_count": len({key[1] for key in left}),
        "repeat_rounds": rounds,
        "initialization": paddle["initialization"],
        "tesseract_probe_wall_seconds": tesseract["probe_wall_seconds"],
        "phases": {},
    }
    result["complete"] = result["sample_count"] == 10
    for phase in ("first", "repeat"):
        left_rows = [row for row in left.values() if row["phase"] == phase]
        right_rows = [row for row in right.values() if row["phase"] == phase]
        result["phases"][phase] = {
            "paired_observations": len(left_rows),
            "paddle_decode_wall_mean_seconds": mean(
                row["decode"]["wall_seconds"] for row in left_rows
            ),
            "paddle_recognition_wall_mean_seconds": mean(
                row["recognition"]["wall_seconds"] for row in left_rows
            ),
            "paddle_recognition_cpu_mean_seconds": mean(
                row["recognition"]["cpu_seconds"] for row in left_rows
            ),
            "tesseract_request_wall_mean_seconds": mean(
                row["request_wall_seconds"] for row in right_rows
            ),
        }
    return result
