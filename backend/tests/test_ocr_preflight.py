from docintel.evaluation import ocr_preflight as preflight


def test_source_identity_records_dirty_checkout(monkeypatch):
    monkeypatch.setattr(
        preflight, "command_output", lambda cmd, **kw: "abc" if "rev-parse" in cmd else "M file"
    )
    assert preflight.source_identity(".") == {"git_commit": "abc", "clean": False}
