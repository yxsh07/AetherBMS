# AetherBMS — Project Architecture & Agent Safety Rules

> **Canonical Cross-Agent Standard**: Root [AGENTS.md](AGENTS.md) is the canonical cross-tool specification (shared by Antigravity, Codex CLI, Claude Code via [CLAUDE.md](CLAUDE.md), and Cursor). Keep rules here strictly synchronized with `AGENTS.md` without conflicts.

This file defines always-active, non-negotiable architectural invariants and agent safety guardrails for the AetherBMS monorepo.

---

## 1. Non-Negotiable Engineering & Workflow Rules

1. **Architectural Separation**: Keep Android (`mobile-android/`), backend (`backend/`), simulation/ingestion (`sim-adapter/`), and web twin (`web-2d-twin/`) code strictly separated. Never import or embed backend/simulation logic inside `mobile-android/`, and never couple FastAPI routes directly to BOPTEST or InfluxDB raw schemas.
2. **Stay Scoped — Never Modify Unrelated Modules**: Modify ONLY files directly related to the active task or approved `/plan`. Never refactor Android composables while working on `backend/` or `sim-adapter/`, and never alter backend services while wiring `mobile-android/`.
3. **Always Plan First**: For any complex or multi-file backend, database, protocol, or architecture change, produce a detailed Implementation Plan artifact (`/plan` or `docs/specs/`) and wait for explicit user approval before editing code.
4. **Confirm Destructive Commands**: Never run destructive shell or database commands (`rm -rf`, `Remove-Item -Recurse -Force`, `docker system prune`, `docker compose down -v`, `DROP TABLE`, `TRUNCATE`, `git reset --hard`, force `git push`) without explicitly outputting `WARNING: POTENTIALLY DESTRUCTIVE ACTION` and waiting for user approval.
5. **Verify Every Change**:
   - Run `pytest` on `backend/` and/or `sim-adapter/` after any Python edits.
   - Verify Android Gradle compilation (e.g., `./gradlew compileDebugKotlin` or `testDebugUnitTest` inside `mobile-android/`) after any Kotlin or Gradle edits.
   - Run `npx tsc --noEmit && npm run build` inside `web-2d-twin/` after frontend edits.
6. **Single Application Database**: Use **PostgreSQL 16 + TimescaleDB** as the single application database for BOTH relational entities (`users`, `sites`, `spaces`, `equipment`, `equipment_edges`, `points`, `alarms`, `work_orders`, `pm_logs`, `attendance_logs`, `audit_logs`) and time-series telemetry hypertables (`telemetry`, `telemetry_5m`). Do NOT introduce a second database engine (no InfluxDB server, MongoDB, or separate relational DB on the backend).
7. **Normalize Engineering Units Before Persisting**:
   - BOPTEST returns temperatures in Kelvin (`K`), volumetric flow in `m3/s`, and electrical power in Watts (`W`).
   - `sim-adapter/` MUST normalize all telemetry to standard engineering units before publishing to MQTT or persisting in TimescaleDB:
     - Temperature: `°C = K - 273.15`
     - Chilled-water flow: `L/s = m3/s * 1000`
     - Power: `kW = W / 1000`
   - When sending control overwrites to BOPTEST `POST /advance/{testid}`, `sim-adapter/` MUST convert `°C` back to Kelvin (`K = °C + 273.15`).
8. **Never Guess Real InfluxDB Schema**: Never assume column names, timestamps, measurement names, tag keys, or unit conventions for files in `data/influx_raw/`. Always inspect the actual files first (`--discover` / header inspection) and generate an explicit point-mapping configuration (`influx_point_map.yaml`) for review before ingesting.

---

## 2. Control Safety Invariants (Mandatory)

1. **Priorities 1–6 Read-Only**: BACnet priority slots `1`–`6` (Manual/Automatic Life Safety, Site Safety Interlocks, Critical Equipment Control, Minimum On/Off anti-short-cycling timers) are strictly read-only from all mobile, web, and REST API surfaces. The backend MUST reject any write or relinquish targeting priority `< 7` with `HTTP 403 Forbidden`, and the Android UI MUST render those controls visibly locked with the blocking priority reason.
2. **Manual Operator Overrides Use Priority 8**: All manual operator overrides from the mobile or web UI MUST target **Priority 8 (`Manual Operator`)** and are restricted to authorized roles (`engineer`, `admin`, `super_admin`; `mechanic` is strictly read-only for actuation).
3. **Mandatory Override Expiry**: Every Priority 8 override MUST include a bounded `expires_at` timestamp (e.g., `30m`, `1h`, or `4h`, max 4 hours). Indefinite manual overrides are forbidden; reject requests missing a valid expiry with `HTTP 422`.
4. **Automatic Relinquish on Expiry**: A backend background task MUST periodically sweep expired Priority 8 overrides (`expires_at <= now()`) and automatically relinquish them, recomputing `present_value` and publishing updated commands over MQTT.
5. **Relinquish Writes `NULL`**: Relinquishing a priority slot MUST write `NULL` (`None`) to that slot (e.g., slot 8) and recompute `active_priority` and `present_value` from the lowest-numbered remaining non-`NULL` slot in slots `1..16`, falling back to `relinquish_default` (level 17) when all 16 slots are `NULL`.
6. **Immutable Control Audit Trail**: Every control operation (Priority 8 override, relinquish, auto-expiry relinquish, rejected priority violation, and alarm acknowledgment) MUST insert an immutable record into `audit_logs` capturing actor, role, asset/point ID, action, priority level, previous/new value, expiry, and UTC timestamp.
7. **Offline Equipment Control Is Prohibited**: Never queue live Priority 8 override or relinquish commands in Android Room SQLite for delayed execution. Whenever the Android client is offline, in `OFFLINE QUEUE` mode, or receiving `STALE` Sparkplug B status, all remote equipment actuation MUST be blocked immediately. (Only CMMS Field Ops—work orders, PM checklists, attendance, and alarm acknowledgments—may queue offline.)
8. **Simulation-Only Prototype**: The prototype MUST operate strictly against IBPSA BOPTEST, local `--mode mock-physics`, or read-only `--mode influx-replay` historical data. Never connect this prototype to live physical HVAC controllers, BACnet/IP field buses, or Modbus PLC networks without dedicated site commissioning and safety sign-off.

---

## 3. UI & Domain Standards

- **ISA-101 High-Performance HMI Integrity (`mobile-android/`)**: Maintain a calm neutral slate/surface palette for normal operating states. Never use bright green fills for normal running equipment or decorative spinning fan/pump animations. Reserve saturated colors strictly for P1–P4 alarms (with redundant color + geometric shape + priority number coding) and active Priority 8 overrides.
- **Semantic Modeling**: Use Project Haystack marker tags + Brick Schema parent-child edges (`equipment_edges`) rather than hardcoding raw BOPTEST or InfluxDB strings inside the Android UI.
- **Sparkplug B Freshness**: Propagate `NBIRTH`/`DBIRTH` and `NDEATH` states so stale or disconnected simulation/edge adapters surface `STALE / OFFLINE` clearly without pretending frozen values are live.

---

## 4. Code Standards

- **Backend (`backend/`) & Simulation (`sim-adapter/`)**: Python 3.11+, full type hints, async FastAPI endpoints, Pydantic v2 schemas, SQLAlchemy 2.x async / parameterized SQL only (never string-interpolated SQL).
- **Android (`mobile-android/`)**: Kotlin Coroutines + `StateFlow`, Jetpack Compose + Material 3, single-activity `NavHost` (`MainActivity.kt`), Compose `Canvas` for 2D floorplan and P&ID schematics, Vico for native trend charts, Room SQLite for offline CMMS outbox.
- **Web 2D Twin (`web-2d-twin/`)**: TypeScript + React 18 + `@xyflow/react` + ECharts, strictly speaking to FastAPI HTTP/WebSocket contracts.

---

## 5. Branch-First, Spec-First & Doc-Sync Workflow

1. **Branch Off `main` Before Editing**: Never edit or commit directly on `main`; always create a branch (`git checkout -b <type>/<slug>`) or Git worktree first.
2. **Spec-First**: Draft a spec in `docs/specs/` (or `/plan` artifact) before multi-file, schema, protocol, or BACnet safety changes.
3. **Doc-Sync Before PR**: Before finishing any PR, update the affected module's `AGENTS.md`, `README.md`, `docs/contracts/` (`python docs/contracts/export_openapi.py --check`), and `docs/adr/` as applicable.
4. **Graphify Reindex After Rebase**: On structural refactors/additions, rebase onto `origin/main` and regenerate `graphify-out/` before pushing final commits.
5. **Worktrees**: Use `.worktreeinclude` for `.env`, `mobile-android/local.properties`, and `mobile-android/debug.keystore`; share one Docker/BOPTEST port stack (`5432`, `1883`, `8000`, `8001`, `5173`) and reuse `.venv`/`node_modules`.
