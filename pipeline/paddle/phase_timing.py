"""Wall and current-process CPU timing for profiler-only phases."""

import time


def measure_phase(call, *args, **kwargs):
    wall = time.perf_counter()
    cpu = time.process_time()
    result = call(*args, **kwargs)
    return result, {
        "wall_seconds": time.perf_counter() - wall,
        "cpu_seconds": time.process_time() - cpu,
    }


def profile_images(inputs, decode, infer, rounds):
    """First pass and repeated calls on the same initialized recognizer."""
    if rounds < 3:
        raise ValueError("At least three repeated rounds required")
    observations = []
    for index in range(rounds + 1):
        for record, data in inputs:
            image, decode_time = measure_phase(decode, data)
            line_count, recognition_time = measure_phase(infer, image)
            if type(line_count) is not int or line_count < 0:
                raise ValueError("Invalid recognition line count")
            observations.append(
                {
                    "round": index,
                    "phase": "first" if index == 0 else "repeat",
                    "sample": record["sample"],
                    "input_sha256": record["input_sha256"],
                    "prepared_sha256": record["prepared_sha256"],
                    "decode": decode_time,
                    "recognition": recognition_time,
                    "line_count": line_count,
                }
            )
    return observations
