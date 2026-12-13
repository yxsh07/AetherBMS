"""JWT authentication endpoints."""

from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import AuthenticatedActor, create_access_token, get_current_user, verify_secret
from app.db.models import User
from app.db.session import get_db
from app.schemas.bms import LoginRequest, TokenResponse, UserMeResponse

router = APIRouter(prefix="/api/v1/auth", tags=["Authentication"])


@router.post("/login", response_model=TokenResponse)
async def login(payload: LoginRequest, db: AsyncSession = Depends(get_db)) -> TokenResponse:
    """Authenticate a user by email and password and issue a signed RBAC JWT."""
    result = await db.execute(select(User).where(User.email == payload.email.strip().lower()))
    user = result.scalar_one_or_none()
    if user is None or not user.is_active or not verify_secret(payload.password, user.password_hash):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid email or password",
        )
    token = create_access_token(user)
    return TokenResponse(
        access_token=token,
        role=user.role,
        email=user.email,
        full_name=user.full_name,
    )


@router.get("/me", response_model=UserMeResponse)
async def me(actor: AuthenticatedActor = Depends(get_current_user)) -> UserMeResponse:
    """Return current authenticated user's profile and RBAC role."""
    return UserMeResponse(
        user_id=actor.user_id,
        email=actor.email,
        full_name=actor.full_name,
        role=actor.role.value,
        site_scope=actor.site_scope,
    )
