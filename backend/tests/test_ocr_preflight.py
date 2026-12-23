from docintel.evaluation import ocr_preflight as preflight


def test_source_identity_records_dirty_checkout(monkeypatch):
    monkeypatch.setattr(
        preflight, "command_output", lambda cmd, **kw: "abc" if "rev-parse" in cmd else "M file"
    )
    assert preflight.source_identity(".") == {"git_commit": "abc", "clean": False}


def test_host_identity_has_no_account_or_environment_dump():
    data = preflight.host_identity()
    assert set(data) == {
        "os",
        "release",
        "architecture",
        "logical_cpus",
        "backend_python",
        "implementation",
    }
