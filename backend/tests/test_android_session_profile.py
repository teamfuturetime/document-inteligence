"""Android URL/profile contract over in-process ASGI, never an emulator/TCP/OCR run."""

from contextlib import contextmanager

import pytest
from fastapi.testclient import TestClient

from docintel.api.app import create_app
from docintel.api.identity import COOKIE_NAME
from docintel.config import Settings
from docintel.domain.auth import SessionState
from docintel.security import hash_password, new_token, token_digest

ORIGIN = "http://localhost:5173"
ALIAS = "http://10.0.2.2:8000"


@contextmanager
def mobile_profile(runtime, *, secure):
    settings = Settings(
        _env_file=None,
        runtime_dir=runtime,
        provider_mode="unconfigured",
        auth_mode="session",
        session_cookie_secure=secure,
        session_ttl_seconds=60,
        cors_origins=[ORIGIN],
    )
    password = new_token()
    with TestClient(create_app(settings, start_worker=False), base_url=ALIAS) as api:
        identities = api.app.state.auth.identities
        encoded = hash_password(password)
        for name in ("alpha", "beta"):
            identities.create_user(name, encoded)
        yield api, password


def login(api, password, name="alpha", headers=None):
    return api.post(
        "/api/v1/auth/login",
        json={"username": name, "password": password},
        headers=headers
        if headers is not None
        else {"Origin": ORIGIN, "X-Requested-With": "docintel"},
    )


def test_default_secure_cookie_does_not_authenticate_the_http_emulator_alias(tmp_path):
    with mobile_profile(tmp_path, secure=True) as (api, password):
        response = login(api, password)
        assert response.status_code == 200
        assert "secure" in response.headers["set-cookie"].lower()
        assert response.json()["user"] is not None
        # A 200 login body does not prove the cookie will be sent on the next request.
        assert api.get("/api/v1/auth/session").json()["user"] is None
        assert api.get("/api/v1/documents").status_code == 401


def test_explicit_debug_profile_keeps_cookie_csrf_and_readiness_truthful(tmp_path):
    with mobile_profile(tmp_path, secure=False) as (api, password):
        assert api.get("/api/v1/health").status_code == 200
        readiness = api.get("/api/v1/readiness")
        assert readiness.status_code == 503
        assert readiness.json()["provider"] == "unconfigured"
        assert api.get("/api/v1/capabilities").json()["ocr_ready"] is False
        response = login(api, password)
        assert response.status_code == 200
        state = SessionState.model_validate_json(response.content)
        assert state.user is not None and state.csrf_token is not None
        cookie = response.headers["set-cookie"].lower()
        assert "httponly" in cookie and "path=/api/v1" in cookie
        assert "samesite=lax" in cookie and "secure" not in cookie
        assert api.get("/api/v1/auth/session").json()["user"]["id"] == state.user.id
        rejected = api.post("/api/v1/auth/logout", headers={"Origin": ORIGIN})
        assert rejected.status_code == 403
        assert api.get("/api/v1/documents").status_code == 200
        logged_out = api.post(
            "/api/v1/auth/logout",
            headers={"Origin": ORIGIN, "X-CSRF-Token": state.csrf_token},
        )
        assert logged_out.status_code == 204
        assert "Max-Age=0" in logged_out.headers["set-cookie"]
        assert api.get("/api/v1/documents").status_code == 401


@pytest.mark.parametrize(
    "headers",
    [
        {},
        {"Origin": ORIGIN},
        {"Origin": "http://10.0.2.2:5173", "X-Requested-With": "docintel"},
    ],
)
def test_debug_transport_does_not_bypass_login_origin_or_requested_with(tmp_path, headers):
    with mobile_profile(tmp_path, secure=False) as (api, password):
        assert login(api, password, headers=headers).status_code == 403
        assert api.get("/api/v1/auth/session").json()["user"] is None


def test_insecure_cookie_profile_cannot_use_emulator_alias_as_login_origin(tmp_path):
    with pytest.raises(ValueError, match="loopback"):
        Settings(
            _env_file=None,
            runtime_dir=tmp_path,
            auth_mode="session",
            session_cookie_secure=False,
            cors_origins=["http://10.0.2.2:5173"],
        )


@pytest.mark.parametrize("invalidation", ["expired", "revoked"])
def test_debug_profile_rejects_expired_or_revoked_session(tmp_path, invalidation):
    with mobile_profile(tmp_path, secure=False) as (api, password):
        assert login(api, password).status_code == 200
        raw = api.cookies.get(COOKIE_NAME)
        identities = api.app.state.auth.identities
        if invalidation == "expired":
            with identities.repository.transaction(write=True) as connection:
                connection.execute("UPDATE sessions SET expires_at=0")
        else:
            identities.revoke(token_digest(raw))
        state = api.get("/api/v1/auth/session")
        assert state.json() == {"mode": "session", "user": None, "csrf_token": None}
        assert state.headers["cache-control"] == "no-store"
        assert api.get("/api/v1/documents").status_code == 401


def test_same_cookie_jar_switches_owner_and_rejects_previous_cookie(tmp_path):
    with mobile_profile(tmp_path, secure=False) as (api, password):
        first = login(api, password).json()
        old_cookie = api.cookies.get(COOKIE_NAME)
        second = login(api, password, name="beta").json()
        assert first["user"]["id"] != second["user"]["id"]
        assert api.get("/api/v1/auth/session").json()["user"] == second["user"]
        stale = api.get("/api/v1/documents", headers={"Cookie": f"{COOKIE_NAME}={old_cookie}"})
        assert stale.status_code == 401
        assert api.get("/api/v1/documents").status_code == 200
