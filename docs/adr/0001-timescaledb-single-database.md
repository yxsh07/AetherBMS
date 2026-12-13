# ADR-0001: PostgreSQL 16 + TimescaleDB as Single Application Database

- **Status**: Accepted
- **Date**: 2026-12-09
- **Scope**: `backend/`, `docker-compose.yml`

## Context
AetherBMS manages relational BMS topology (`users`, `sites`, `spaces`, `equipment`, `equipment_edges`, `points`, `alarms`, `work_orders`, `pm_logs`, `attendance_logs`, `audit_logs`) alongside high-frequency HVAC telemetry, 5-minute continuous aggregates, and historical InfluxDB replay streams. Running a second time-series engine (such as an InfluxDB server) alongside Postgres complicates transactional joins between assets, active alarms, and trend history.

## Decision
Use **PostgreSQL 16 + TimescaleDB** (`timescale/timescaledb:latest-pg16`) as the **sole application database**. Store time-series points in the `telemetry` hypertable (`(time, point_id)` primary key) and downsample in TimescaleDB continuous aggregate `telemetry_5m` (`backend/app/db/init.sql`).

## Consequences
- **Positive**: Single ACID database for relational Brick/Haystack graphs, RBAC audit logs, and time-series queries; simpler Docker stack and CI migrations (`alembic/`).
- **Trade-offs / Constraints**: Do not introduce InfluxDB servers, MongoDB, or separate databases in `docker-compose.yml` or `backend/`.
- **Verification**: Isolated SQLAlchemy async integration tests (`backend/tests/conftest.py`) and Postgres Docker healthcheck + Alembic migrations (`0001_initial_schema.py`, `0002_multifloor_hospital.py`).
