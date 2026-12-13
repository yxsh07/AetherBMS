# AetherBMS — Cross-Agent Engineering & Safety Contract

This file is the **canonical single source of truth** across AI coding tools (Antigravity, Codex CLI, Claude Code, Cursor).
Tool shims (`CLAUDE.md`, `GEMINI.md`) defer to the invariants defined here. When editing inside a subsystem directory, also read that folder's scoped `AGENTS.md` before making changes.

---

## 1. Repository Map & Module Boundaries

| Path | Responsibility | Scoped Guide |
| :--- | :--- | :--- |
| `backend/` | FastAPI async REST + `/ws/telemetry`, PostgreSQL 16 + TimescaleDB, BACnet 16-level priority arbitration, HVAC FDD, Mosquitto Sparkplug B bridge, Audit CSV/XLSX reports | [backend/AGENTS.md](backend/AGENTS.md) |
| `sim-adapter/` | IBPSA BOPTEST REST bridge (`multizone_office_simple_air`), local `--mode mock-physics` fallback, InfluxDB replay (`--mode influx-replay`), SI unit normalization | [sim-adapter/AGENTS.md](sim-adapter/AGENTS.md) |
| `mobile-android/` | Kotlin + Jetpack Compose Android client (`com.aistudio.aetherbms.hxkprv`), Ktor REST/WS, Room CMMS offline outbox, Vico charts, Clinical CAD Canvas & P&ID views | [mobile-android/AGENTS.md](mobile-android/AGENTS.md) |
| `web-2d-twin/` | React 18 + TypeScript + Vite + `@xyflow/react` + ECharts multi-floor 2D simulation twin (`http://localhost:5173`) | [web-2d-twin/AGENTS.md](web-2d-twin/AGENTS.md) |
| `docs/adr/` | Architecture Decision Records (`0000-template.md`, `0001`–`0004`) | [docs/adr/README.md](docs/adr/README.md) |
| `docs/contracts/` | Exported FastAPI `openapi.json`, Sparkplug B / MQTT `mqtt_schemas.json`, schema check helper | [docs/contracts/README.md](docs/contracts/README.md) |
| `docs/specs/` | Feature & protocol specification templates for Spec-Driven PRs | [docs/specs/README.md](docs/specs/README.md) |
| `.agents/skills/` | Domain workflow skills (`prototype-bootstrap-and-demo`, `timescaledb-hvac-backend`, `boptest-adapter`, `android-cloud-bridge`, `aetherbms-e2e-testing`) | — |
| `graphify-out/` | Pre-indexed structural knowledge graph (`GRAPH_REPORT.md`, `graph.json`) for fast codebase queries | — |

---

## 2. Non-Negotiable Engineering Rules

1. **Strict Architectural Separation**: Keep `mobile-android/`, `backend/`, `sim-adapter/`, and `web-2d-twin/` decoupled. Never embed backend/simulation logic inside `mobile-android/`, and never couple FastAPI routes directly to raw BOPTEST or InfluxDB file schemas.
2. **Scoped Edits Only**: Modify ONLY files directly related to the active task or approved plan/spec. Never perform unrequested cross-module refactors.
3. **Plan Before Complex Changes**: Produce a concise spec (`docs/specs/`) or Implementation Plan before modifying database schemas, BACnet control safety, API contracts, or cross-module flows.
4. **Confirm Destructive Commands**: Never execute destructive filesystem/git/Docker/DB commands (`rm -rf`, `Remove-Item -Recurse -Force`, `docker compose down -v`, `DROP TABLE`, `TRUNCATE`, `git reset --hard`, force `git push`) without explicit confirmation (`WARNING: POTENTIALLY DESTRUCTIVE ACTION`).
5. **Single Application Database**: Use **PostgreSQL 16 + TimescaleDB** for both relational entities (`users`, `sites`, `spaces`, `equipment`, `equipment_edges`, `points`, `alarms`, `work_orders`, `pm_logs`, `attendance_logs`, `audit_logs`) and telemetry hypertables (`telemetry`, `telemetry_5m`). Do not introduce a second DB engine.
6. **SI Unit Normalization (`sim-adapter/`)**:
   - Ingested telemetry MUST convert BOPTEST SI units (`K -> °C = K - 273.15`, `m3/s -> L/s = m3/s * 1000`, `W -> kW = W / 1000`) before publishing to MQTT / TimescaleDB.
   - Control overwrites sent back to BOPTEST `POST /advance/{testid}` MUST convert `°C -> K = °C + 273.15`.
7. **Never Guess Raw Dataset Schemas**: Always inspect actual files in `data/influx_raw/` (`--discover`) and validate mappings via `sim-adapter/influx_point_map.yaml` before replay ingestion. Never commit raw datasets (`data/`) to Git.

---

## 3. Mandatory BACnet Control & Offline Safety Invariants

1. **Priorities 1–6 Read-Only**: BACnet slots `1–6` (Life Safety, Interlocks, Critical Control, Min On/Off) are strictly read-only. Backend MUST reject writes or relinquishes targeting priority `< 7` with `HTTP 403 Forbidden`.
2. **Bounded Priority 8 Manual Overrides**: Operator overrides MUST target **Priority 8 (`Manual Operator`)**, are restricted to `engineer`, `admin`, and `super_admin` (`mechanic` is strictly read-only), and MUST specify a bounded `expires_at` (max 4 hours; missing/invalid expiry -> `HTTP 422`).
3. **Auto-Relinquish & `NULL` Reset**: A background sweeper periodically relinquishes expired Priority 8 slots (`expires_at <= now()`). Relinquishing writes `NULL` (`None`) to slot 8 and recomputes `present_value` from the lowest remaining non-`NULL` slot (`1..16`, or `relinquish_default` level 17).
4. **Immutable Audit Logs**: Every Priority 8 override, relinquish, auto-expiry relinquish, rejected priority/RBAC violation, login, and alarm ack MUST append an immutable `audit_logs` record.
5. **Offline Actuation Prohibited**: `mobile-android/` MUST NEVER queue equipment override or relinquish commands in Room SQLite. Offline queueing is permitted solely for CMMS Field Ops (`work_orders`, `pm_logs`, attendance, and alarm acks). Any `OFFLINE` or `STALE` Sparkplug B status must lock remote actuation immediately.
6. **Simulation-Only Boundary**: Operate strictly against IBPSA BOPTEST, `--mode mock-physics`, or read-only `--mode influx-replay`. Never attach live physical BMS/BACnet/Modbus hardware without site commissioning sign-off.

---

## 4. Portable Skills & Tooling Conventions

- **Skills (`.agents/skills/`)**: Read the matching `SKILL.md` before working in a domain:
  - `prototype-bootstrap-and-demo` -> `.agents/skills/prototype-bootstrap-and-demo/SKILL.md` (**Read this FIRST whenever setting up dependencies, installing BOPTEST/Android Emulator headlessly, or running a one-prompt full-stack demo**)
  - `timescaledb-hvac-backend` -> `.agents/skills/timescaledb-hvac-backend/SKILL.md`
  - `boptest-adapter` -> `.agents/skills/boptest-adapter/SKILL.md`
  - `android-cloud-bridge` -> `.agents/skills/android-cloud-bridge/SKILL.md`
  - `aetherbms-e2e-testing` -> `.agents/skills/aetherbms-e2e-testing/SKILL.md`
- **Graphify (`graphify-out/`)**: Query `graphify-out/GRAPH_REPORT.md` or run `graphify query "<question>"` to trace cross-module relationships before broad searches. Never commit transient `graphify-out/.graphify_*` runtime files.
- **Repomix (`repomix.config.json`)**: Generate scoped context bundles on demand (`npx repomix backend`, `npx repomix sim-adapter`, `npx repomix mobile-android`, `npx repomix web-2d-twin`). Raw datasets (`data/`), `.venv/`, `node_modules/`, `boptest*`, and build folders are excluded. Never commit generated `repomix-output*` files.
- **Local Memory (`claude-mem`)**: Any local `claude-mem` index/observations remain strictly machine-local and gitignored (`claude-mem/`, `.claude-mem/`). Promote durable architectural knowledge into `docs/adr/` or `AGENTS.md`.

---

## 5. Branch-First, Spec-First & Doc-Sync Workflow

1. **Branch Off `main` Before Editing**: Never edit source files or commit directly on `main`. Always branch first (`git checkout -b <type>/<short-slug>`) or create an isolated worktree (`git worktree add ../AtherBMS-<slug> -b <type>/<short-slug>`). Local `.githooks/pre-commit` and `.claude/settings.json` hooks enforce this guard.
2. **Spec-First for Complex Changes**: Draft a spec from `docs/specs/_SPEC_TEMPLATE.md` (or `/plan` Implementation Plan) before altering DB schemas, API/MQTT contracts, or BACnet priority safety logic.
3. **Mandatory Doc-Sync Before Finishing Any PR**:
   - Update the touched subsystem's scoped `AGENTS.md` (`backend/`, `sim-adapter/`, `mobile-android/`, `web-2d-twin/`) whenever module structure, commands, or invariants change.
   - Update root `README.md` if setup steps, architecture diagrams, KPI/FDD formulas, or CLI flags change.
   - Keep `docs/contracts/openapi.json` synced (`python docs/contracts/export_openapi.py`) and update `docs/contracts/mqtt_schemas.json` on MQTT payload changes.
   - Record architectural decisions in `docs/adr/` (`0000-template.md`).
4. **Rebuild `graphify-out/` After Rebase**: For structural changes (new/moved modules, renamed packages, or significant service refactors), rebase onto `origin/main` first and rebuild `graphify-out/` (`GRAPH_REPORT.md`, `graph.json`, `graph.html`) excluding `.graphify_*` and `graphify-out/cache/`.

### Git Worktree Best Practices

- **Include Untracked Essentials via `.worktreeinclude`**: `.env`, `mobile-android/local.properties`, and `mobile-android/debug.keystore` are listed in `.worktreeinclude` for automatic copy into new worktrees.
- **Single Shared Docker & BOPTEST Port Rule**: Run only one shared `docker compose` stack (`TimescaleDB :5432`, `Mosquitto :1883`, `FastAPI :8000/:8080`, `BOPTEST :8001`, `web-2d-twin :5173`) per host machine. Run worktree tests against isolated SQLite fixtures (`pytest`) or point worktree `sim-adapter` scripts at the shared broker without starting conflicting containers.
- **Reuse `.venv` & `node_modules` Across Worktrees**: Avoid cloning ~1 GB of duplicate environments per worktree—reuse the main checkout's `backend/.venv`, `sim-adapter/.venv`, and `web-2d-twin/node_modules` unless `requirements.txt` or `package-lock.json` changed.

---

## 6. Turnkey Prototype Dependencies & One-Prompt Agent Bootstrap

Because this repository is a **full-stack prototype**, fresh clones omit heavy external runtimes (`boptest-upstream/`, Python `.venv/`, `web-2d-twin/node_modules/`, Android SDK + `Pixel_8_API_34` AVD, and `mobile-android/debug.keystore`). Any AI coding agent (`Codex CLI`, `Claude Code`, `Antigravity`, `Cursor`) MUST install and launch missing components autonomously via `.agents/skills/prototype-bootstrap-and-demo/SKILL.md` without asking the user to click through Android Studio GUI wizards:

1. **Docker Core (`docker-compose.yml`)**: `cp .env.example .env && docker compose up -d --build` (TimescaleDB PG16 `:5432`, Mosquitto `:1883`, FastAPI `:8000` / `:8080`).
2. **IBPSA BOPTEST (`boptest-upstream/`, port `8001`)**: Clone `https://github.com/ibpsa/project1-boptest`, add `docker-compose.override.yml` mapping web `"8001:8000"` (`!override`, avoiding collision with FastAPI `:8000`), and run `docker compose up -d web worker provision`.
3. **Simulation Adapter (`sim-adapter/.venv`)**: Install `sim-adapter/requirements.txt` and run `python -u sim-adapter/boptest_bridge.py --mode boptest --boptest-url http://localhost:8001 --tick-interval 3.0` (or `--mode mock-physics` for instant fallback).
4. **Web 2D Twin (`web-2d-twin/`)**: `npm ci && npm run dev` (`http://127.0.0.1:5173`).
5. **Headless Android SDK + Reference Emulator (`Pixel_8_API_34`)**: Install `platform-tools`, `emulator`, `platforms;android-36`, `build-tools;36.0.0`, and `system-images;android-34;google_apis;x86_64` via `sdkmanager`, create `Pixel_8_API_34` (`--device "pixel_8"`) via `avdmanager`, boot `emulator` in the background, generate `debug.keystore` via `keytool` if missing, run `./gradlew installDebug --no-daemon`, and launch `com.aistudio.aetherbms.hxkprv`.

---

## 7. Verification Commands (Run After Changes)

```powershell
# 1. Backend tests & OpenAPI contract check
cd backend && python -m pytest tests -v
cd .. && python docs/contracts/export_openapi.py --check

# 2. Simulation adapter tests
cd sim-adapter && python -m pytest tests -v

# 3. Web 2D Twin typecheck & production build
cd web-2d-twin && npm ci && npx tsc --noEmit && npm run build

# 4. Android unit tests & Kotlin compilation
cd mobile-android && ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon
```
