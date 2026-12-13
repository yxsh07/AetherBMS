"""Runtime settings for AetherBMS FastAPI backend."""

from __future__ import annotations

from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "AetherBMS Cloud API"
    database_url: str = "postgresql+asyncpg://aether:aether_dev_pass@localhost:5432/aetherbms"
    mqtt_host: str = "localhost"
    mqtt_port: int = 1883
    mqtt_enabled: bool = True
    site_id: str = "hospital01"

    jwt_secret_key: str = "dev-change-me-in-production-aetherbms-2026"
    jwt_algorithm: str = "HS256"
    jwt_expire_minutes: int = 480

    expiry_sweep_interval_seconds: int = 30
    stale_threshold_seconds: int = 60


@lru_cache
def get_settings() -> Settings:
    return Settings()
