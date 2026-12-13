"""JWT-authenticated WebSocket endpoint /ws/telemetry."""

from __future__ import annotations

from datetime import datetime, timezone

from fastapi import APIRouter, HTTPException, WebSocket, WebSocketDisconnect, status

from app.core.security import decode_access_token
from app.db.session import get_session_factory
from app.schemas.bms import TelemetryFrameDto
from app.services.snapshot_builder import build_building_snapshot
from app.services.ws_manager import ws_manager

router = APIRouter(tags=["WebSocket Telemetry"])


@router.websocket("/ws/telemetry")
async def telemetry_websocket(websocket: WebSocket) -> None:
    """Authenticate JWT token via query param or Bearer header and stream TelemetryFrameDto."""
    token = websocket.query_params.get("token")
    if not token:
        auth_header = websocket.headers.get("authorization", "")
        if auth_header.lower().startswith("bearer "):
            token = auth_header[7:].strip()

    if not token:
        await websocket.close(code=status.WS_1008_POLICY_VIOLATION, reason="Missing JWT token")
        return

    try:
        decode_access_token(token)
    except HTTPException:
        await websocket.close(code=status.WS_1008_POLICY_VIOLATION, reason="Invalid JWT token")
        return

    await ws_manager.connect(websocket)
    try:
        factory = get_session_factory()
        async with factory() as db:
            snapshot = await build_building_snapshot(db)
        initial_frame = TelemetryFrameDto(
            event_type="snapshot_init",
            server_time_ms=int(datetime.now(timezone.utc).timestamp() * 1000),
            snapshot=snapshot,
        )
        await websocket.send_text(initial_frame.model_dump_json())

        while True:
            msg = await websocket.receive_text()
            if msg.strip().lower() == "ping":
                await websocket.send_text("pong")
    except WebSocketDisconnect:
        ws_manager.disconnect(websocket)
    except Exception:  # noqa: BLE001
        ws_manager.disconnect(websocket)
