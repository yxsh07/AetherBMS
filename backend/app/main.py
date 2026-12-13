"""FastAPI application entrypoint, lifespan tasks (auto-relinquish sweep + MQTT bridge), and routers."""

from __future__ import annotations

import asyncio
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api.auth import router as auth_router
from app.api.bms import router as bms_router
from app.api.ws import router as ws_router
from app.core.config import get_settings
from app.db.models import Base
from app.db.seed import seed_database
from app.db.session import get_engine, get_session_factory
from app.services.mqtt_bridge import mqtt_bridge
from app.services.priority_array import sweep_expired_overrides
from app.services.snapshot_builder import build_building_snapshot
from app.services.ws_manager import ws_manager

logger = logging.getLogger(__name__)


async def _expiry_sweep_loop(stop_event: asyncio.Event, interval_seconds: int) -> None:
    """Periodically auto-relinquish expired Priority 8 overrides."""
    while not stop_event.is_set():
        try:
            await asyncio.wait_for(stop_event.wait(), timeout=interval_seconds)
            break
        except asyncio.TimeoutError:
            pass

        try:
            factory = get_session_factory()
            async with factory() as db:
                relinquished = await sweep_expired_overrides(
                    db, publish_command=mqtt_bridge.publish_command
                )
                if relinquished:
                    snapshot = await build_building_snapshot(db)
                    await ws_manager.broadcast_snapshot(snapshot, event_type="auto_relinquish")
        except Exception as exc:  # noqa: BLE001
            logger.warning("Expiry sweep error: %s", exc)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    settings = get_settings()
    engine = get_engine()
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)
        if conn.dialect.name == "postgresql":
            from sqlalchemy import text

            for stmt in (
                "ALTER TABLE spaces ADD COLUMN IF NOT EXISTS floor_code VARCHAR(16) NOT NULL DEFAULT '1F'",
                "ALTER TABLE spaces ADD COLUMN IF NOT EXISTS metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb",
                "ALTER TABLE equipment ADD COLUMN IF NOT EXISTS floor_code VARCHAR(16) NOT NULL DEFAULT '1F'",
                "ALTER TABLE equipment ADD COLUMN IF NOT EXISTS subsystem VARCHAR(64) NOT NULL DEFAULT 'hvac'",
                "ALTER TABLE equipment ADD COLUMN IF NOT EXISTS metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb",
                "ALTER TABLE points ADD COLUMN IF NOT EXISTS floor_code VARCHAR(16) NOT NULL DEFAULT '1F'",
                "ALTER TABLE points ADD COLUMN IF NOT EXISTS category VARCHAR(64) NOT NULL DEFAULT 'telemetry'",
            ):
                await conn.execute(text(stmt))

    factory = get_session_factory()
    async with factory() as db:
        await seed_database(db)

    stop_event = asyncio.Event()
    tasks: list[asyncio.Task[None]] = [
        asyncio.create_task(_expiry_sweep_loop(stop_event, settings.expiry_sweep_interval_seconds))
    ]
    if settings.mqtt_enabled:
        tasks.append(asyncio.create_task(mqtt_bridge.run_forever(stop_event)))

    try:
        yield
    finally:
        stop_event.set()
        for task in tasks:
            task.cancel()
        await asyncio.gather(*tasks, return_exceptions=True)


def create_app() -> FastAPI:
    settings = get_settings()
    application = FastAPI(
        title=settings.app_name,
        version="0.1.0",
        lifespan=lifespan,
    )
    application.add_middleware(
        CORSMiddleware,
        allow_origins=[
            "http://localhost:5173",
            "http://127.0.0.1:5173",
            "http://localhost:4173",
            "http://127.0.0.1:4173",
            "http://localhost:3000",
            "http://localhost:8080",
        ],
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )
    application.include_router(auth_router)
    application.include_router(bms_router)
    application.include_router(ws_router)

    @application.get("/health", tags=["Health"])
    async def health() -> dict[str, object]:
        return {
            "status": "ok",
            "mqtt_connected": mqtt_bridge.is_connected,
            "ws_clients": ws_manager.active_count,
        }

    return application


app = create_app()
