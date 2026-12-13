"""Async MQTT Sparkplug B subscriber/publisher bridging Mosquitto to TimescaleDB, FDD, and WebSockets."""

from __future__ import annotations

import asyncio
import json
import logging
from datetime import datetime, timezone
from typing import Any

import aiomqtt
from sqlalchemy import select, update
from sqlalchemy.dialects.postgresql import insert as pg_insert
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import get_settings
from app.db.models import Point, Telemetry, utcnow
from app.db.session import get_session_factory
from app.services.fdd_engine import FddEngine
from app.services.snapshot_builder import build_building_snapshot
from app.services.ws_manager import ws_manager

logger = logging.getLogger(__name__)


class MqttSparkplugBridge:
    """Handles Sparkplug B NBIRTH/NDEATH freshness, telemetry ingestion, and command publication."""

    def __init__(self, fdd_engine: FddEngine | None = None) -> None:
        self.fdd_engine = fdd_engine or FddEngine()
        self._client: aiomqtt.Client | None = None
        self._connected = False

    @property
    def is_connected(self) -> bool:
        return self._connected

    async def publish_command(self, command: dict[str, Any]) -> None:
        """Publish a Priority 8 override or relinquish command to the edge adapter topic."""
        if self._client is None or not self._connected:
            logger.debug("MQTT offline; skipping command publish for %s", command.get("point_id"))
            return
        settings = get_settings()
        topic = f"bms/v1/commands/{settings.site_id}"
        try:
            await self._client.publish(topic, json.dumps(command), qos=1)
        except Exception as exc:  # noqa: BLE001
            logger.warning("Failed to publish MQTT command: %s", exc)

    async def ingest_telemetry_payload(
        self,
        db: AsyncSession,
        payload: dict[str, Any],
    ) -> None:
        """Persist normalized telemetry samples, run FDD, and broadcast snapshot."""
        ts_raw = payload.get("timestamp")
        ts = datetime.fromisoformat(ts_raw) if isinstance(ts_raw, str) else utcnow()
        if ts.tzinfo is None:
            ts = ts.replace(tzinfo=timezone.utc)

        metrics: dict[str, float] = {}
        raw_metrics = payload.get("metrics", {})
        if isinstance(raw_metrics, dict):
            for key, val in raw_metrics.items():
                if isinstance(val, (int, float)):
                    metrics[str(key)] = float(val)
        elif isinstance(payload.get("points"), list):
            for item in payload["points"]:
                if isinstance(item, dict) and "point_id" in item and "value" in item:
                    metrics[str(item["point_id"])] = float(item["value"])

        if not metrics:
            return

        existing_points = (
            await db.execute(select(Point).where(Point.id.in_(list(metrics.keys()))))
        ).scalars().all()
        points_by_id = {p.id: p for p in existing_points}

        dialect_name = db.bind.dialect.name if db.bind is not None else "sqlite"
        if dialect_name == "postgresql":
            rows = [{"time": ts, "point_id": pid, "value": val, "quality": "ok"} for pid, val in metrics.items()]
            stmt = pg_insert(Telemetry).values(rows)
            stmt = stmt.on_conflict_do_update(
                index_elements=["time", "point_id"],
                set_={"value": stmt.excluded.value, "quality": stmt.excluded.quality},
            )
            await db.execute(stmt)
        else:
            for point_id, value in metrics.items():
                await db.merge(Telemetry(time=ts, point_id=point_id, value=value, quality="ok"))

        for point_id, value in metrics.items():
            point = points_by_id.get(point_id)
            if point is not None:
                point.cur_val = value
                point.cur_status = "LIVE"
                point.updated_at = ts

        await db.commit()
        await self.fdd_engine.evaluate_batch(db)
        snapshot = await build_building_snapshot(db)
        await ws_manager.broadcast_snapshot(snapshot, event_type="snapshot_delta")

    async def handle_sparkplug_status(self, db: AsyncSession, message_type: str) -> None:
        """Update point freshness on NBIRTH/DBIRTH vs NDEATH."""
        msg_upper = message_type.upper()
        if msg_upper in {"NDEATH", "DDEATH"}:
            await db.execute(update(Point).values(cur_status="STALE", updated_at=utcnow()))
            await db.commit()
            snapshot = await build_building_snapshot(db, device_status_override="STALE")
            await ws_manager.broadcast_snapshot(snapshot, event_type="device_stale")
        elif msg_upper in {"NBIRTH", "DBIRTH"}:
            await db.execute(update(Point).values(cur_status="LIVE", updated_at=utcnow()))
            await db.commit()
            snapshot = await build_building_snapshot(db, device_status_override="LIVE")
            await ws_manager.broadcast_snapshot(snapshot, event_type="device_birth")

    async def run_forever(self, stop_event: asyncio.Event) -> None:
        """Maintain resilient MQTT subscription loop with exponential reconnect backoff."""
        settings = get_settings()
        backoff = 2
        while not stop_event.is_set():
            try:
                async with aiomqtt.Client(hostname=settings.mqtt_host, port=settings.mqtt_port) as client:
                    self._client = client
                    self._connected = True
                    backoff = 2
                    await client.subscribe(f"spBv1.0/{settings.site_id}/#")
                    await client.subscribe(f"bms/v1/telemetry/{settings.site_id}")
                    logger.info("Connected to Mosquitto MQTT at %s:%s", settings.mqtt_host, settings.mqtt_port)

                    async for message in client.messages:
                        if stop_event.is_set():
                            break
                        topic = str(message.topic)
                        try:
                            payload = json.loads(message.payload.decode("utf-8"))
                        except Exception:  # noqa: BLE001
                            continue

                        factory = get_session_factory()
                        try:
                            async with factory() as db:
                                if topic.startswith("spBv1.0/"):
                                    parts = topic.split("/")
                                    msg_type = parts[2] if len(parts) > 2 else ""
                                    if msg_type in {"NBIRTH", "DBIRTH", "NDEATH", "DDEATH"}:
                                        await self.handle_sparkplug_status(db, msg_type)
                                    elif msg_type in {"NDATA", "DDATA"} and isinstance(payload, dict):
                                        await self.ingest_telemetry_payload(db, payload)
                                elif topic.startswith("bms/v1/telemetry/") and isinstance(payload, dict):
                                    await self.ingest_telemetry_payload(db, payload)
                        except Exception as msg_exc:  # noqa: BLE001
                            logger.warning("Failed to ingest MQTT message on %s: %s", topic, msg_exc)
            except asyncio.CancelledError:
                break
            except Exception as exc:  # noqa: BLE001
                self._connected = False
                self._client = None
                logger.warning("MQTT connection unavailable (%s); retrying in %ss", exc, backoff)
                try:
                    await asyncio.wait_for(stop_event.wait(), timeout=backoff)
                except asyncio.TimeoutError:
                    pass
                backoff = min(backoff * 2, 30)
        self._connected = False
        self._client = None


mqtt_bridge = MqttSparkplugBridge()
