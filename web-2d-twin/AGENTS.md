# `web-2d-twin/` — Scoped Agent Guide

Read root [AGENTS.md](../AGENTS.md) before modifying components, schemas, or Vite config in `web-2d-twin/`.

---

## Module Structure (`src/`)

- `App.tsx`, `main.tsx`, `index.css` — Top-level application shell and styling.
- `api/bmsClient.ts`, `hooks/useBmsTwin.ts`, `types/bms.ts` — FastAPI REST + `/ws/telemetry` client hooks and TypeScript types (`VITE_API_BASE_URL` defaults to `http://localhost:8000`).
- `components/`:
  - `LoginGate.tsx` — RBAC operator login matching backend JWT accounts.
  - `FloorSwitcherBar.tsx` — Switcher across `PLANT`, `B2`, `B1`, `GF`, and `1F`–`11F`.
  - `HospitalFloorCard.tsx`, `MultiFloorCadCanvas.tsx` — Interactive architectural clinical floorplan maps.
  - `PlantSchematicCard.tsx` — Live HVAC P&ID schematic (`@xyflow/react`).
  - `ControlInspectorDrawer.tsx` — Priority 8 bounded override/relinquish drawer + Audit report CSV/XLSX download actions.
  - `TemperatureTrendCard.tsx`, `ZonesStatusCard.tsx` — ECharts live trends and ASHRAE/NABH compliance cards.
- `assets/hvac/` — Custom SVG/React Flow node & flow edge assets (`ChillerAsset`, `PrimaryPumpAsset`, `MainAhuAsset`, `VavDamperAsset`, `AnimatedFlowEdge`, CAD blueprints).

---

## Non-Negotiable Rules Here

1. **Contract-Only Integration**: Speak exclusively to FastAPI HTTP/WebSocket endpoints (`VITE_API_BASE_URL`). Never embed direct BOPTEST HTTP calls or Python logic inside `web-2d-twin/`.
2. **BACnet P1–P6 Safety**: Keep Priority `1–6` read-only in control drawers, enforce bounded Priority 8 expiry, and respect `mechanic` read-only permissions.
3. **Never Commit Build/Dependency Folders**: `node_modules/` and `dist/` must stay gitignored.

---

## Build & Typecheck Commands

```bash
cd web-2d-twin
npm ci
npx tsc --noEmit
npm run build
```
