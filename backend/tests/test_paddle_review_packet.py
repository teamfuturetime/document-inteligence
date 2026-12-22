import pytest

from docintel.evaluation import paddle_review_packet as packet


def test_packet_requires_all_and_only_fixed_roles():
    roles = packet.role_filenames()
    assert len(roles) == 9
    assert roles["native-workflow"] == "native-workflow.json"
    packet.check_roles(roles)
    with pytest.raises(ValueError, match="nine receipt roles"):
        packet.check_roles({**roles, "other": "other.json"})
    with pytest.raises(ValueError, match="nine receipt roles"):
        packet.check_roles({})


def test_snapshot_rejects_empty_and_oversized_receipts(tmp_path, monkeypatch):
    from docintel.evaluation import paddle_decision

    paths = {}
    for role, name in packet.role_filenames().items():
        path = tmp_path / name
        path.write_bytes(b"{}")
        paths[role] = path
    assert packet.snapshot_receipts(paths)["paddle"] == b"{}"
    monkeypatch.setattr(paddle_decision, "MAX_RECEIPT_BYTES", 2)
    paths["paddle"].write_bytes(b"123")
    with pytest.raises(ValueError, match="byte budget"):
        packet.snapshot_receipts(paths)
    paths["paddle"].write_bytes(b"")
    with pytest.raises(ValueError, match="byte budget"):
        packet.snapshot_receipts(paths)


def test_manifest_binds_byte_identity_and_role_order():
    import hashlib

    receipts = {role: role.encode() for role in packet.ROLES}
    result = packet.packet_manifest(receipts)
    assert list(result["receipts"]) == list(packet.ROLES)
    assert result["receipts"]["paddle"]["sha256"] == hashlib.sha256(b"paddle").hexdigest()
    assert result["receipts"]["paddle"]["bytes"] == 6
    receipts["paddle"] += b" "
    assert packet.packet_manifest(receipts) != result


def test_packet_writer_is_deterministic_and_refuses_overwrite(tmp_path):
    receipts = {role: role.encode() for role in packet.ROLES}
    one, two = tmp_path / "one.zip", tmp_path / "two.zip"
    packet.write_packet(one, receipts)
    packet.write_packet(two, receipts)
    assert one.read_bytes() == two.read_bytes()
    with pytest.raises(FileExistsError):
        packet.write_packet(one, receipts)


def test_archive_reader_rejects_extra_or_duplicate_members(tmp_path):
    from zipfile import ZipFile

    receipts = {role: role.encode() for role in packet.ROLES}
    path = tmp_path / "packet.zip"
    packet.write_packet(path, receipts)
    assert set(packet.read_packet(path)) == {"manifest.json", *packet.role_filenames().values()}
    with ZipFile(path, "a") as archive:
        archive.writestr("../extra.json", b"{}")
    with pytest.raises(ValueError, match="Unexpected or duplicate"):
        packet.read_packet(path)
    duplicate = tmp_path / "duplicate.zip"
    packet.write_packet(duplicate, receipts)
    with pytest.warns(UserWarning), ZipFile(duplicate, "a") as archive:
        archive.writestr("paddle.json", b"{}")
    with pytest.raises(ValueError, match="Unexpected or duplicate"):
        packet.read_packet(duplicate)


def test_packet_digest_check_rejects_tampered_receipt_even_with_valid_zip(tmp_path):
    from zipfile import ZipFile

    path = tmp_path / "packet.zip"
    receipts = {role: role.encode() for role in packet.ROLES}
    packet.write_packet(path, receipts)
    assert packet.unpack_verified(path) == receipts
    entries = packet.read_packet(path)
    entries["paddle.json"] += b"!"
    altered = tmp_path / "altered.zip"
    with ZipFile(altered, "w") as archive:
        for name, content in entries.items():
            archive.writestr(name, content)
    with pytest.raises(ValueError, match="manifest mismatch"):
        packet.unpack_verified(altered)


def test_reproduce_packet_uses_exact_snapshot_and_runs_verifier(tmp_path):
    import subprocess

    receipts = {role: role.encode() for role in packet.ROLES}
    verifier = tmp_path / "verifier.py"
    verifier.write_text(
        "import json,sys\nfrom pathlib import Path\n"
        "args=dict(zip(sys.argv[1::2],sys.argv[2::2]))\n"
        "assert Path(args['--paddle']).read_bytes()==b'paddle'\n"
        "Path(args['--output']).write_text(json.dumps({'result':'ok'}))\n",
        encoding="utf-8",
    )
    report, digest = packet.reproduce_packet(receipts, verifier)
    assert report == {"result": "ok"}
    assert len(digest) == 64
    receipts["paddle"] = b"wrong"
    with pytest.raises(subprocess.CalledProcessError):
        packet.reproduce_packet(receipts, verifier)


def test_failed_decision_verification_does_not_publish_packet(tmp_path):
    import subprocess

    paths = {}
    for role, filename in packet.role_filenames().items():
        path = tmp_path / filename
        path.write_bytes(b"{}")
        paths[role] = path
    verifier = tmp_path / "fail.py"
    verifier.write_text("raise SystemExit(1)", encoding="utf-8")
    output = tmp_path / "packet.zip"
    with pytest.raises(subprocess.CalledProcessError):
        packet.create_verified_packet(paths, output, verifier)
    assert not output.exists()
