# `backend/` — Scoped Agent Guide

Read root [AGENTS.md](../AGENTS.md) and `.agents/skills/timescaledb-hvac-backend/SKILL.md` before changing database schemas, BACnet priority rules, or API endpoints.

---

## Module Structure

- `app/main.py` — FastAPI entrypoint, lifespan setup, background Priority 8 expiry sweeper (`_expiry_sweep_loop`), CORS, `/health`, and MQTT startup.
- `app/core/config.py`, `app/core/security.py` — Pydantic Settings, JWT HS256 token creation/verification, `bcrypt` hashing, and RBAC dependencies (`mechanic`, `engineer`, `admin`, `super_admin`).
- `app/db/models.py`, `app/db/session.py`, `app/db/init.sql` — Async SQLAlchemy 2.x models and TimescaleDB hypertable (`telemetry`, `telemetry_5m` continuous aggregate). Single Postgres DB only.
- `app/db/seed.py`, `app/db/multifloor_seed.py` — Idempotent virtual hospital + multi-floor `PLANT`, `B2`–`B1`, `GF`, `1F`–`11F` equipment/points/user seeding.
- `alembic/versions/` — Schema migrations (`0001_initial_schema.py`, `0002_multifloor_hospital.py`).
- `app/api/auth.py`, `app/api/bms.py`, `app/api/ws.py` — Auth (`/api/v1/auth/login`, `/me`), BMS REST routes (building/floor snapshots, trends, P8 override/relinquish, alarm ack, tickets, PM logs, audit logs + CSV/XLSX report downloads), and `/ws/telemetry`.
- `app/services/`:
  - `priority_array.py` — BACnet 16-level arbitration + Priority 8 expiry sweep + immutable `audit_logs` inserts.
  - `fdd_engine.py` — Low Delta-T Syndrome, Chiller Efficiency Drift, ASHRAE/NABH zone breaches, and parent-child root-cause alarm clustering.
  - `mqtt_bridge.py` — Mosquitto subscriber (`spBv1.0/{site_id}/#`, `bms/v1/telemetry/{site_id}`) and command publisher (`bms/v1/commands/{site_id}`).
  - `snapshot_builder.py`, `audit_report.py`, `ws_manager.py` — Floor/building DTO aggregation, CSV/OpenXML `.xlsx` report builders, and WebSocket broadcasts.

---

## Non-Negotiable Rules Here

1. **BACnet Priorities 1–6 Read-Only**: Any write or relinquish targeting priority `< 7` MUST raise `HTTP 403` and write a rejection audit log.
2. **Priority 8 Expiry & `NULL` Relinquish**: Manual overrides MUST target slot 8 (`engineer` / `admin` / `super_admin` only) with `expires_at` (`<= 4h`, otherwise `HTTP 422`). Relinquishing writes `NULL` (`None`) and recomputes `present_value`.
3. **Contracts**: Keep `docs/contracts/openapi.json` synced whenever schemas/routes change (`python docs/contracts/export_openapi.py --check`).
4. **Parameterized Queries Only**: Never use string-interpolated SQL.

---

## Test & Verification Commands

```bash
cd backend
python -m pytest tests -v
# Runs isolated SQLite (aiosqlite) + MQTT_ENABLED=false via tests/conftest.py
```

When running locally against Docker infrastructure:
```bash
docker compose up -d --build timescaledb mosquitto backend
```
