---
name: timescaledb-hvac-backend
description: Builds and maintains the FastAPI backend, PostgreSQL 16 + TimescaleDB hypertable schema, Haystack/Brick asset graph, JWT RBAC, BACnet 16-level priority engine, HVAC FDD/alarm clustering services, and MQTT Sparkplug B / WebSocket streams. Use when creating or editing database migrations, API routes, WebSocket streams, priority arbitration, or FDD rules in backend/ or docker-compose.yml.
---

# TimescaleDB + FastAPI HVAC Backend Skill

## Responsibilities

- Own `docker-compose.yml` (infrastructure stack: `timescale/timescaledb:latest-pg16`, `eclipse-mosquitto:2`, `backend/`) and all Python 3.11+ services inside `backend/`.
- Maintain **PostgreSQL 16 + TimescaleDB** as the single application database for both relational entities and time-series hypertables.
- Model facility topology using the **Project Haystack + Brick Schema** hybrid (`haystack_tags JSONB` + `equipment_edges`) so FDD and UI never depend on raw BOPTEST or InfluxDB tag names.
- Enforce **IEC 62443-3-3 aligned 4-tier RBAC** (`mechanic`, `engineer`, `admin`, `super_admin`) and **BACnet 16-level priority arbitration** (Priorities 1–6 read-only, Priority 8 manual overrides with mandatory expiry, `NULL` relinquish, immutable `audit_logs`).
- Compute thermodynamic plant KPIs, evaluate deterministic **HVAC FDD rules**, and perform **parent-child alarm clustering** to eliminate alarm fatigue.
- Bridge MQTT Sparkplug B (`NBIRTH` / `DBIRTH` / `NDEATH` / telemetry / commands) to REST endpoints and the live `ws://<host>/ws/telemetry` stream matching `mobile-android/` DTOs.

## Dependencies

- **Docker Images**:
  - `timescale/timescaledb:latest-pg16` (PostgreSQL 16 + TimescaleDB)
  - `eclipse-mosquitto:2` (MQTT broker on port `1883`)
- **Python 3.11+ Packages (`backend/requirements.txt` or `pyproject.toml`)**:
  - `fastapi`
  - `uvicorn[standard]`
  - `pydantic>=2`
  - `sqlalchemy[asyncio]`
  - `asyncpg`
  - `alembic`
  - `python-jose[cryptography]`
  - `passlib[bcrypt]`
  - `aiomqtt`
  - `websockets`
  - `pytest`, `pytest-asyncio`, `httpx`

## Execution Steps

1. **Infrastructure & Broker (`docker-compose.yml`, `backend/Dockerfile`)**:
   - Define services for `timescaledb` (`timescale/timescaledb:latest-pg16`), `mosquitto` (`eclipse-mosquitto:2`), and `backend` (FastAPI on port `8000`) with healthchecks and persistent volumes.
   - Keep `sim-adapter/` decoupled over MQTT/PostgreSQL and avoid port collision with BOPTEST (default BOPTEST on host port `8001` when `backend` occupies `8000`).

2. **Unified Database Schema (`backend/app/db/init.sql` & SQLAlchemy Models)**:
   - Enable `CREATE EXTENSION IF NOT EXISTS timescaledb;`.
   - Create relational tables:
     - `users`: `id`, `email`, `password_hash`, `role` (`mechanic`, `engineer`, `admin`, `super_admin`), `pin_hash`, `site_scope`.
     - `sites`: `id`, `name`, `floor_label`.
     - `spaces`: `id`, `site_id`, `boptest_zone_id` (`cor`, `nor`, `sou`, `eas`, `wes`), `name`, `clinical_class`, `temp_min`, `temp_max`, `rh_min`, `rh_max`, `min_ach`.
     - `equipment`: `id`, `site_id`, `space_id`, `name`, `brick_class`, `haystack_tags JSONB`, `floor_x`, `floor_y`, `qr_code`.
     - `equipment_edges`: `parent_equip_id`, `child_equip_id`, `relation` (`feeds`, `hasPoint`, `isPartOf`).
     - `points`: `id`, `equip_id`, `source_tag`, `unit`, `min_val`, `max_val`, `priority_array JSONB` (16 slots), `relinquish_default`, `active_priority`, `expires_at`, `cur_val`, `cur_status` (`LIVE`, `STALE`, `FAULT`), `updated_at`.
     - `alarms`: `id`, `equip_id`, `point_id`, `priority` (`P1`–`P4`), `title`, `subsystem`, `measured_value`, `limit_value`, `root_cause_alarm_id` (self-FK), `suppressed` (bool), `is_acknowledged`, `acknowledged_by`, `acknowledged_at`, `created_at`.
     - `work_orders`, `pm_logs`, `attendance_logs`, `audit_logs` (append-only control & ack log).
   - Create TimescaleDB hypertable & rollup:
     - `telemetry (time TIMESTAMPTZ NOT NULL, point_id TEXT NOT NULL, value DOUBLE PRECISION NOT NULL, quality TEXT DEFAULT 'ok')` with `SELECT create_hypertable('telemetry', 'time', if_not_exists => TRUE);` and index `(point_id, time DESC)`.
     - Create 5-minute continuous aggregate `telemetry_5m` for fast mobile trend queries.
   - Seed demo users (`mechanic@hospital.demo`, `engineer@hospital.demo`, `admin@hospital.demo`) and the 5-zone Virtual Multispecialty Hospital Brick graph (`CH-01 -> CHWP-01 -> AHU-01 -> 5 Clinical Zones`, plus `HP-01`) on startup.

3. **BACnet 16-Level Priority & RBAC Service (`backend/app/services/priority_array.py`, `backend/app/core/security.py`)**:
   - Implement `resolve_priority_array(array_16: list[float | None], relinquish_default: float) -> tuple[int, float]` returning `(winning_slot_1_to_17, present_value)`.
   - Reject any override or relinquish request targeting priority `< 7` (Slots 1–6) with `HTTP 403 Forbidden` and write an audit entry.
   - Enforce RBAC: only `engineer`, `admin`, `super_admin` may write or relinquish Priority 8 (`mechanic` receives `HTTP 403 Forbidden`).
   - Require `auto_relinquish_minutes` (`1..240`, e.g., `30`, `60`, `240`) on every Priority 8 write; compute `expires_at` in UTC and reject missing/out-of-range expiry with `HTTP 422`.
   - Relinquishing writes `None` (`NULL`) to slot 8 and recomputes `active_priority` and `cur_val`.
   - Run a background `asyncio` task every 30s to sweep `expires_at <= now()`, relinquish expired Priority 8 slots to `NULL`, insert an immutable `audit_logs` row, and publish the new command state to MQTT.

4. **Thermodynamic KPIs, HVAC FDD & Parent-Child Clustering (`backend/app/services/fdd_engine.py`)**:
   - On each normalized telemetry batch (`°C`, `L/s`, `kW`), compute:
     - `delta_t_c = chwr_c - chws_c`
     - `cooling_kw = flow_lps * 4.186 * delta_t_c`
     - `cooling_tr = cooling_kw / 3.517`
     - `cop = cooling_kw / chiller_power_kw` and `kw_per_tr = chiller_power_kw / cooling_tr` (guarded with `cooling_tr > 5.0`)
   - Evaluate deterministic FDD rules:
     - **Low Delta-T Syndrome (P2 High)**: `delta_t_c < 3.5` and `cooling_tr > 10.0` for 3 consecutive steps.
     - **Chiller Efficiency Drift (P3 Medium)**: `cop < 0.85 * rated_cop` (or `kw_per_tr > 1.35` for air-cooled chiller) for 3 consecutive steps.
     - **ASHRAE 170 / NABH Clinical Breach (P1 Critical)**: Any clinical zone `temp_c` or `rh_percent` outside its `spaces` envelope (e.g., OT/ICU RH outside `30–60%`, NICU RH outside `45–60%`).
     - **Simultaneous Heating & Cooling (P3 Medium)**: AHU cooling valve `> 20%` and zone reheat valve `> 20%` concurrently.
   - **Parent-Child Clustering**: Before raising a zone or AHU alarm, traverse `equipment_edges` upstream. If a parent Chiller or AHU has an active P1/P2 fault, attach `root_cause_alarm_id` to the upstream fault and mark `suppressed = TRUE`.

5. **MQTT Sparkplug B Bridge & API Routes (`backend/app/services/mqtt_bridge.py`, `backend/app/api/`)**:
   - Subscribe to Sparkplug B topics (`spBv1.0/hospital01/#`) and track edge/device `NBIRTH`/`DBIRTH` (`LIVE`) vs. `NDEATH` (`STALE`).
   - Expose REST endpoints matching `mobile-android/app/src/main/java/com/example/network/AetherBmsApiService.kt` and `BmsNetworkModels.kt` (plus `/api/v1/auth/login` and `/health`):
     - `GET /api/v1/building/snapshot`
     - `GET /api/v1/points/{id}/trends?range=24h`
     - `POST /api/v1/points/{id}/override`
     - `POST /api/v1/points/{id}/relinquish`
     - `POST /api/v1/alarms/{id}/ack`
     - `POST /api/v1/tickets`
     - `POST /api/v1/pm-logs`
     - `WS /ws/telemetry` (broadcasting `TelemetryFrameDto` JSON on every telemetry tick, `NDEATH` stale transition, or command ACK).

## Verification & Tests

Run `pytest backend/tests/ -v` after any Python change in `backend/` and verify all cases pass:
- Priority 8 override succeeds for `engineer`/`admin`, requires `auto_relinquish_minutes` (max 240), and inserts an immutable `audit_logs` record.
- Priority 1–6 write or relinquish returns `HTTP 403 Forbidden`.
- `mechanic` attempting Priority 8 override returns `HTTP 403 Forbidden`.
- Relinquish sets slot 8 to `NULL` and falls back to the next lowest active priority or `relinquish_default`.
- Background expiry sweep automatically relinquishes expired Priority 8 overrides and audits the change.
- FDD triggers Low Delta-T Syndrome only after 3 consecutive qualifying steps (`delta_t_c < 3.5` and `cooling_tr > 10`).
- Parent-child clustering suppresses downstream AHU/zone alarms (`suppressed = True`, `root_cause_alarm_id` set) when parent `CH-01` has an active P1/P2 fault.
- Sparkplug `NDEATH` flips telemetry freshness to `STALE` and emits a WebSocket frame update.
