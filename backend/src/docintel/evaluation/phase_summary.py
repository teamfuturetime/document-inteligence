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
