import importlib.util
import subprocess
import sys

import pytest

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location("paddle_probe", ROOT / "pipeline/paddle/probe.py")
assert SPEC and SPEC.loader
probe = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(probe)


@pytest.mark.parametrize(
    "event",
    [
        "socket.connect",
        "socket.getaddrinfo",
        "socket.gethostbyname",
        "socket.gethostbyname_ex",
        "socket.gethostbyaddr",
        "socket.getnameinfo",
        "socket.sendto",
        "socket.sendmsg",
    ],
)
def test_probe_rejects_outbound_network_events(event):
    with pytest.raises(RuntimeError, match="Network access is forbidden"):
        probe.deny_network(event, ())


def test_cpu_check_missing_interpreter_does_not_prepare_any_files(tmp_path):
    result = subprocess.run(
        [
            sys.executable,
            str(ROOT / "scripts/check_paddle_cpu.py"),
            "--python",
            str(tmp_path / "missing-python"),
            "--root",
            str(tmp_path / "models"),
        ],
        capture_output=True,
        text=True,
        check=False,
    )
    assert result.returncode != 0
    assert "Missing optional Paddle CPU interpreter" in result.stderr
    assert not (tmp_path / "models").exists()
