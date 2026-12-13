# AetherBMS — Cloud HVAC Building Management & Co-Simulation Platform

AetherBMS is a multi-floor hospital Building Management System (BMS) combining a **FastAPI + PostgreSQL 16 / TimescaleDB + Mosquitto Sparkplug B** cloud backend, an **IBPSA BOPTEST** physical HVAC co-simulation adapter (`multizone_office_simple_air` + InfluxDB replay + mock physics fallback), a **React Flow Web 2D Digital Twin**, and a **Kotlin + Jetpack Compose Android Field Operator app** with safe BACnet 16-level priority control.

---

## Mobile App Preview

| RBAC Operator Login | Live Plant & Multi-Floor Assets | Clinical Floorplan CAD (2F) | Illustrated Plant & P&ID | Field Ops & Audit Export |
| :---: | :---: | :---: | :---: | :---: |
| ![RBAC Login](docs/screenshots/android-rbac-login.jpg) | ![Multi-Floor Assets](docs/screenshots/android-overview-live.jpg) | ![Floorplan CAD](docs/screenshots/android-floorplan-cad.jpg) | ![Plant P&ID](docs/screenshots/android-plant-pid.jpg) | ![Field Ops Audit](docs/screenshots/android-fieldops-audit.jpg) |

---

## Architecture Overview

```text
+--------------------+     Sparkplug B / MQTT      +-----------------------------------+
|   sim-adapter/     | --------------------------> |         Mosquitto Broker          |
| - BOPTEST bridge   |   telemetry, NBIRTH/NDEATH  |         (Eclipse Mosquitto 2)     |
| - InfluxDB replay  | <-------------------------- +-----------------------------------+
| - Mock physics     |     Priority 8 commands                  |             ^
+--------------------+                                          v             | MQTT
         |                                           +-----------------------------------+
         v HTTP /advance/{testid} (SI: K, m3/s, W)   |          backend/ (FastAPI)       |
+--------------------+                               | - RBAC JWT + Audit CSV/XLSX       |
|  IBPSA BOPTEST     |                               | - BACnet 16-level Priority Engine |
|  (Docker Worker)   |                               | - FDD & Root-Cause Alarm Cluster  |
+--------------------+                               | - PostgreSQL 16 + TimescaleDB     |
                                                     +-----------------------------------+
                                                           ^ REST + /ws/telemetry ^
                                            +--------------+                      +--------------+
                                            |                                                    |
                             +-------------------------------+                    +-----------------------------+
                             |       mobile-android/         |                    |        web-2d-twin/         |
                             | Kotlin + Compose + Ktor + Room|                    | React 18 + React Flow +     |
                             | (CMMS offline outbox only)    |                    | ECharts multi-floor twin    |
                             +-------------------------------+                    +-----------------------------+
```

### Core Safety & Engineering Design
- **BACnet 16-Level Priority Arbitration**: Priorities `1–6` are read-only (`HTTP 403`). Authorized roles (`engineer`, `admin`, `super_admin`) issue bounded **Priority 8** manual overrides with mandatory expiry (`30m`–`4h`), automatic background relinquishment, and immutable `audit_logs` (exportable as CSV and 2-sheet `.xlsx` reports).
- **Offline CMMS Only**: Android Room SQLite queues field tickets, PM sign-offs, and acknowledgments offline, while strictly blocking remote equipment actuation when `OFFLINE` or `STALE`.
- **Unit Normalization**: `sim-adapter/` converts BOPTEST SI measurements (`K -> °C`, `m3/s -> L/s`, `W -> kW`) before MQTT ingestion and converts `°C -> K` for BOPTEST control inputs.

---

## Repository Layout

```text
AetherBMS/
├── AGENTS.md                 # Canonical cross-agent engineering & safety rules
├── CLAUDE.md                 # Claude Code thin shim (@AGENTS.md)
├── GEMINI.md                 # Antigravity / Gemini safety alignment
├── docker-compose.yml        # TimescaleDB, Mosquitto MQTT, FastAPI backend
├── repomix.config.json       # Context bundling config (excludes data/, .venv/, node_modules/)
├── .github/                  # GitHub Actions CI + Pull Request template
├── .agents/skills/           # Reusable agent domain skills
├── backend/                  # FastAPI + TimescaleDB + BACnet + FDD backend
├── sim-adapter/              # IBPSA BOPTEST + InfluxDB replay + mock physics bridge
├── mobile-android/           # Kotlin Jetpack Compose Android operator application
├── web-2d-twin/              # React Flow + ECharts 2D simulation twin UI
├── docs/
│   ├── adr/                  # Architecture Decision Records
│   ├── contracts/            # OpenAPI JSON + MQTT/Sparkplug B schemas
│   ├── screenshots/          # Application screenshots
│   └── specs/                # Feature specification templates for PRs
└── graphify-out/             # Indexed codebase knowledge graph (GRAPH_REPORT.md)
```

---

## Prerequisites

- **Docker Engine & Docker Compose v2** (PostgreSQL 16 + TimescaleDB, Mosquitto 2, optional BOPTEST)
- **Python 3.11+** (tested on 3.11 & 3.14 for `backend/` and `sim-adapter/`)
- **Node.js 20+** (tested on Node 22/24 for `web-2d-twin/`)
- **JDK 17 or 21** + Android SDK Platform 36 (`mobile-android/`)

---

## Quick Start

### 1. Environment Setup
```bash
cp .env.example .env
```

### 2. Start Infrastructure & FastAPI Backend
```bash
docker compose up -d --build
# FastAPI Swagger UI: http://localhost:8000/docs (also mapped on :8080)
# Health check:      http://localhost:8000/health
```

### 3. Run Simulation Adapter (`sim-adapter/`)
Create a virtualenv and install dependencies:
```bash
python -m venv sim-adapter/.venv
# Windows: sim-adapter\.venv\Scripts\activate
# Linux/macOS: source sim-adapter/.venv/bin/activate
pip install -r sim-adapter/requirements.txt
```
Run either the lightweight local physics simulator or full IBPSA BOPTEST (`http://localhost:8001`):
```bash
# Option A: Lightweight local physics fallback (no BOPTEST container required)
python -u sim-adapter/boptest_bridge.py --mode mock-physics --tick-interval 2.5

# Option B: IBPSA BOPTEST co-simulation (requires BOPTEST web/worker running on :8001)
python -u sim-adapter/boptest_bridge.py --mode boptest --boptest-url http://localhost:8001 --tick-interval 3.0
```

### 4. Start Web 2D Digital Twin (`web-2d-twin/`)
```bash
cd web-2d-twin
npm ci
npm run dev
# Open http://localhost:5173
```

### 5. Build & Run Android App (`mobile-android/`)
```bash
cd mobile-android
./gradlew compileDebugKotlin assembleDebug
# Emulator connects to host backend via http://10.0.2.2:8000 (or :8080)
```
Demo RBAC accounts seeded in PostgreSQL/TimescaleDB (password: `demo-pass`):
- `mechanic@hospital.demo` (read-only equipment, field ops)
- `engineer@hospital.demo` (Priority 8 overrides, PM sign-off)
- `admin@hospital.demo` (full plant control + audit clear/export)

---

## Verification & Local CI Checks

Run all test and contract checks before opening a PR:

```bash
# Backend unit & API tests (uses isolated SQLite fixture)
cd backend && pytest tests -v

# Check OpenAPI contract matches FastAPI app
python docs/contracts/export_openapi.py --check

# Simulation adapter unit tests
cd sim-adapter && pytest tests -v

# Web 2D Twin TypeScript + Vite build
cd web-2d-twin && npm ci && npx tsc --noEmit && npm run build

# Android unit tests + Kotlin compilation
cd mobile-android && ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon
```

---

## Contributor & AI Tooling Workflow

1. **Cross-Agent Context**: Start from `AGENTS.md` (`CLAUDE.md` imports `@AGENTS.md`; `GEMINI.md` stays aligned), then read the scoped `<module>/AGENTS.md` for the directory you modify.
2. **Spec-Driven Changes**: For multi-file, schema, or control-logic features, draft a spec from [docs/specs/_SPEC_TEMPLATE.md](docs/specs/_SPEC_TEMPLATE.md) and record architectural decisions in [docs/adr/](docs/adr/README.md).
3. **Scoped AI Context Bundles**:
   - Inspect codebase structure quickly via [graphify-out/GRAPH_REPORT.md](graphify-out/GRAPH_REPORT.md) (or `graphify query "<topic>"`).
   - Generate a focused Repomix pack for one subsystem at a time (e.g., `npx repomix backend`); do not commit generated `repomix-output*` files or place raw CSV datasets in tracked folders.
