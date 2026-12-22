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
