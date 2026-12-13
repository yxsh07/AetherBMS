"""WebSocket connection registry and TelemetryFrameDto broadcaster."""

from __future__ import annotations

import logging
from datetime import datetime, timezone

from fastapi import WebSocket

from app.schemas.bms import BuildingSnapshotDto, TelemetryFrameDto

logger = logging.getLogger(__name__)


class TelemetryWebSocketManager:
    """Tracks connected /ws/telemetry clients and broadcasts snapshot frames."""

    def __init__(self) -> None:
        self._connections: set[WebSocket] = set()

    @property
    def active_count(self) -> int:
        return len(self._connections)

    async def connect(self, websocket: WebSocket) -> None:
        await websocket.accept()
        self._connections.add(websocket)

    def disconnect(self, websocket: WebSocket) -> None:
        self._connections.discard(websocket)

    async def broadcast_snapshot(
        self,
        snapshot: BuildingSnapshotDto,
        *,
        event_type: str = "snapshot_delta",
    ) -> None:
        if not self._connections:
            return
        frame = TelemetryFrameDto(
            event_type=event_type,
            server_time_ms=int(datetime.now(timezone.utc).timestamp() * 1000),
            snapshot=snapshot,
        )
        payload = frame.model_dump_json()
        stale: list[WebSocket] = []
        for ws in list(self._connections):
            try:
                await ws.send_text(payload)
            except Exception as exc:  # noqa: BLE001
                logger.debug("Removing closed WebSocket client: %s", exc)
                stale.append(ws)
        for ws in stale:
            self.disconnect(ws)


ws_manager = TelemetryWebSocketManager()
