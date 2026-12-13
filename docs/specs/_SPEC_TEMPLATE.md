# Spec: <Feature or Change Title>

- **Author**: `@handle`
- **Date**: YYYY-MM-DD
- **Status**: Draft | In Review | Approved | Implemented
- **Affected Modules**: `backend/` | `sim-adapter/` | `mobile-android/` | `web-2d-twin/` | `docs/contracts/`

## 1. Problem & Goal
Describe the user/operator need or defect and concrete success criteria.

## 2. Architecture & Contract Impact
- **REST / WebSocket Changes**: (Note any updates needed in `docs/contracts/openapi.json`)
- **MQTT / Sparkplug B Changes**: (Note any updates needed in `docs/contracts/mqtt_schemas.json` or `sim-adapter/point_mapping.yaml`)
- **Database / Migrations**: (Alembic revision details — must preserve TimescaleDB single-DB invariant)
- **SI Units**: (Confirm `°C`, `L/s`, `kW` canonical normalization)

## 3. Safety & RBAC Checklist
- [ ] Priorities `1–6` remain strictly read-only (`HTTP 403`)
- [ ] Manual overrides target Priority `8` with bounded expiry (`<= 4h`)
- [ ] Audit logging added for every control/RBAC action
- [ ] Offline remote actuation stays blocked in `mobile-android/`
- [ ] Simulation-only isolation preserved (no physical controller drivers)

## 4. Verification Plan
List exact automated tests (`pytest`, `tsc`, `vite build`, `./gradlew`) and live E2E checks required before merge.
