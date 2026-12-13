"""JWT authentication, bcrypt password hashing, and 4-tier RBAC dependencies."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from typing import Callable

import bcrypt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from jose import JWTError, jwt
from pydantic import BaseModel
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import get_settings
from app.db.models import User, UserRole
from app.db.session import get_db

bearer_scheme = HTTPBearer(auto_error=False)


class AuthenticatedActor(BaseModel):
    user_id: str
    email: str
    full_name: str
    role: UserRole
    site_scope: str


def hash_secret(plain_secret: str) -> str:
    """Hash a password or PIN with bcrypt."""
    return bcrypt.hashpw(plain_secret.encode("utf-8"), bcrypt.gensalt()).decode("utf-8")


def verify_secret(plain_secret: str, hashed_secret: str) -> bool:
    """Verify a plaintext password or PIN against a bcrypt hash."""
    try:
        return bcrypt.checkpw(plain_secret.encode("utf-8"), hashed_secret.encode("utf-8"))
    except ValueError:
        return False


def create_access_token(user: User, expires_minutes: int | None = None) -> str:
    """Issue a signed JWT containing subject, email, role, and site scope."""
    settings = get_settings()
    expire_delta = timedelta(minutes=expires_minutes or settings.jwt_expire_minutes)
    now = datetime.now(timezone.utc)
    payload = {
        "sub": user.id,
        "email": user.email,
        "full_name": user.full_name,
        "role": user.role,
        "site_scope": user.site_scope,
        "iat": int(now.timestamp()),
        "exp": int((now + expire_delta).timestamp()),
    }
    return jwt.encode(payload, settings.jwt_secret_key, algorithm=settings.jwt_algorithm)


def decode_access_token(token: str) -> AuthenticatedActor:
    """Validate and decode a JWT into an AuthenticatedActor."""
    settings = get_settings()
    try:
        payload = jwt.decode(token, settings.jwt_secret_key, algorithms=[settings.jwt_algorithm])
        user_id = str(payload.get("sub", ""))
        email = str(payload.get("email", ""))
        full_name = str(payload.get("full_name", email))
        role_raw = str(payload.get("role", ""))
        site_scope = str(payload.get("site_scope", "hospital01"))
        if not user_id or not email or not role_raw:
            raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid token claims")
        role = UserRole(role_raw)
    except (JWTError, ValueError) as exc:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Could not validate credentials",
            headers={"WWW-Authenticate": "Bearer"},
        ) from exc

    return AuthenticatedActor(
        user_id=user_id,
        email=email,
        full_name=full_name,
        role=role,
        site_scope=site_scope,
    )


async def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
    db: AsyncSession = Depends(get_db),
) -> AuthenticatedActor:
    """FastAPI dependency validating Bearer JWT and active user record."""
    if credentials is None or not credentials.credentials:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authentication required",
            headers={"WWW-Authenticate": "Bearer"},
        )
    actor = decode_access_token(credentials.credentials)
    result = await db.execute(select(User).where(User.id == actor.user_id, User.is_active.is_(True)))
    user = result.scalar_one_or_none()
    if user is None:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="User not found or inactive",
            headers={"WWW-Authenticate": "Bearer"},
        )
    return AuthenticatedActor(
        user_id=user.id,
        email=user.email,
        full_name=user.full_name,
        role=UserRole(user.role),
        site_scope=user.site_scope,
    )


def require_roles(*allowed_roles: UserRole) -> Callable[..., AuthenticatedActor]:
    """Build a FastAPI dependency restricting an endpoint to the given RBAC roles."""
    allowed_set = set(allowed_roles)

    async def _dependency(actor: AuthenticatedActor = Depends(get_current_user)) -> AuthenticatedActor:
        if actor.role not in allowed_set:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail=f"Role '{actor.role.value}' is not authorized for this action",
            )
        return actor

    return _dependency
