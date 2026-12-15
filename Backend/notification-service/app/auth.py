"""Resolve the caller to its SplitPay profile UUID.

The notification inbox is per-user: every notification row belongs to the
SplitPay profile UUID of a user, the same id the domain events carry in their
payloads. Mirrors the savings-service identity rules:

- JWT mode: the Keycloak token is verified against the realm JWKS, then
  account-service (`GET /api/users/me`) resolves the profile UUID behind the
  Keycloak subject;
- dev mode: the caller is identified by the `X-Dev-User` header (a raw profile
  UUID short-circuits, anything else is resolved through account-service too).
"""

import json
import logging
import time
from functools import lru_cache
from typing import Optional
from uuid import UUID

import jwt
import requests
from fastapi import Header, HTTPException, status

from .config import settings

logger = logging.getLogger("notification-service.auth")

_ALGORITHM = "RS256"
_CACHE_TTL = 3600  # seconds between JWKS refreshes


@lru_cache(maxsize=1)
def _jwks() -> dict:
    logger.info("Fetching JWKS from %s", settings.jwks_uri)
    resp = requests.get(settings.jwks_uri, timeout=10)
    resp.raise_for_status()
    return resp.json()


_jwks_fetched_at = 0.0


def _public_key(kid: str) -> "jwt.algorithms.Algorithm":
    """Return the RSA public key matching the token's kid, refreshing JWKS if needed."""
    global _jwks_fetched_at
    now = time.time()
    if now - _jwks_fetched_at > _CACHE_TTL:
        _jwks.cache_clear()
        _jwks_fetched_at = now
    keys = _jwks().get("keys", [])
    for key in keys:
        if key.get("kid") == kid:
            return jwt.algorithms.RSAAlgorithm.from_jwk(json.dumps(key))
    raise HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Token signed by an unknown key",
    )


def _decode_token(token: str) -> dict:
    try:
        unverified = jwt.get_unverified_header(token)
    except jwt.InvalidTokenError as exc:
        raise HTTPException(status_code=401, detail=f"Malformed token: {exc}") from exc

    kid = unverified.get("kid")
    if not kid:
        raise HTTPException(status_code=401, detail="Token header missing kid")

    public_key = _public_key(kid)
    try:
        return jwt.decode(
            token,
            public_key,
            algorithms=[_ALGORITHM],
            issuer=settings.keycloak_issuer_uri,
            options={"verify_aud": False},
        )
    except jwt.ExpiredSignatureError as exc:
        raise HTTPException(status_code=401, detail="Token expired") from exc
    except jwt.InvalidIssuerError as exc:
        raise HTTPException(status_code=401, detail="Invalid token issuer") from exc
    except jwt.InvalidTokenError as exc:
        raise HTTPException(status_code=401, detail=f"Invalid token: {exc}") from exc


def _is_uuid(value: str) -> bool:
    try:
        UUID(value)
    except (ValueError, AttributeError):
        return False
    return True


def _resolve_profile_id(headers: dict) -> str:
    """Ask account-service for the SplitPay profile behind the given auth headers."""
    url = f"{settings.account_service_url}/api/users/me"
    try:
        resp = requests.get(url, headers=headers, timeout=5)
    except requests.RequestException as exc:
        raise HTTPException(status_code=503, detail="account-service is unreachable") from exc

    if resp.status_code == 404:
        raise HTTPException(status_code=404, detail="No SplitPay profile is linked to this identity")
    if resp.status_code == 401:
        raise HTTPException(status_code=401, detail="Invalid credentials")
    if not resp.ok:
        raise HTTPException(status_code=502, detail=f"account-service error ({resp.status_code})")

    user_id = (resp.json() or {}).get("id")
    if not user_id:
        raise HTTPException(status_code=502, detail="account-service returned no profile id")
    return str(user_id)


def get_current_user_id(
    authorization: Optional[str] = Header(default=None),
    x_dev_user: Optional[str] = Header(default=None),
) -> str:
    """FastAPI dependency: the SplitPay profile UUID of the caller."""
    if settings.dev_profile and x_dev_user and x_dev_user.strip():
        identity = x_dev_user.strip()
        if _is_uuid(identity):
            return identity
        return _resolve_profile_id({"X-Dev-User": identity})

    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(status_code=401, detail="Missing or malformed Authorization header")

    token = authorization.split(" ", 1)[1].strip()
    _decode_token(token)  # verifies signature + issuer before delegating
    return _resolve_profile_id({"Authorization": authorization})
