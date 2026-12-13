## Summary
Describe what changed and why.

- Linked Spec: `docs/specs/...` (or `N/A — small scoped fix`)
- Linked ADR: `docs/adr/...` (if architectural)

## Modules Touched
- [ ] `backend/`
- [ ] `sim-adapter/`
- [ ] `mobile-android/`
- [ ] `web-2d-twin/`
- [ ] `docs/` / CI / Agent Configs

## Safety & Repository Hygiene Checklist
- [ ] Followed module isolation and `AGENTS.md` / `GEMINI.md` invariants
- [ ] Priorities `1–6` remain read-only; Priority `8` overrides require bounded expiry and audit logging
- [ ] No offline equipment actuation queued in Android Room SQLite
- [ ] All BOPTEST/InfluxDB telemetry normalized to canonical units (`°C`, `L/s`, `kW`)
- [ ] Updated `docs/contracts/openapi.json` / `mqtt_schemas.json` if API or MQTT payloads changed
- [ ] Verified no raw datasets (`data/`), `.env`, keystores, `.venv/`, `node_modules/`, or files > 10 MB are staged

## Verification Run Locally
- [ ] `cd backend && pytest tests -v`
- [ ] `python docs/contracts/export_openapi.py --check`
- [ ] `cd sim-adapter && pytest tests -v`
- [ ] `cd web-2d-twin && npm ci && npx tsc --noEmit && npm run build`
- [ ] `cd mobile-android && ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon`
