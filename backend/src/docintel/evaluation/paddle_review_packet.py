"""Portable local evidence packets for the Paddle development experiment."""

ROLES = (
    "paddle",
    "tesseract",
    "comparison",
    "performance",
    "regions",
    "transcript-manifest",
    "phases",
    "prepared-manifest",
    "native-workflow",
)
VERSION = "paddle-review-packet-v1"


def role_filenames():
    return {role: f"{role}.json" for role in ROLES}


def check_roles(entries):
    if set(entries) != set(ROLES):
        raise ValueError("Evidence packet requires exactly nine receipt roles")
