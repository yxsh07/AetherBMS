# ADR-0003: IBPSA BOPTEST SI Unit Normalization & Simulation Isolation

- **Status**: Accepted
- **Date**: 2026-12-10
- **Scope**: `sim-adapter/`, `backend/`

## Context
IBPSA BOPTEST (`multizone_office_simple_air`) exposes Modelica measurements and actuator overwrites in base SI units (Kelvin, `m3/s`, Watts), whereas hospital HVAC operators, ASHRAE 170 / NABH compliance checks, and `web-2d-twin` / `mobile-android` use canonical building engineering units (`°C`, `L/s`, `kW`). Simultaneously, raw hospital datasets in `data/influx_raw/` have heterogeneous column headers that must not leak into FastAPI schemas.

## Decision
Isolate all simulator and replay protocol translation inside `sim-adapter/`:
1. `sim-adapter/units.py` normalizes telemetry (`°C = K - 273.15`, `L/s = m3/s * 1000`, `kW = W / 1000`) **before** publishing to Mosquitto MQTT (`bms/v1/telemetry/{site_id}`, `spBv1.0/{site_id}/DDATA/sim-adapter`).
2. Priority 8 commands received on `bms/v1/commands/{site_id}` are converted back (`K = °C + 273.15`) inside `BoptestSimulationBridge.build_boptest_advance_payload()` before calling `POST /advance/{testid}`.
3. FastAPI consumes canonical normalized points via MQTT and never couples directly to BOPTEST FMU keys or `data/influx_raw/` CSV headers.

## Consequences
- **Positive**: UI and backend stay unit-consistent and decoupled from simulation backends (`boptest`, `mock-physics`, `influx-replay`).
- **Trade-offs / Constraints**: Physical BMS field bus drivers remain out of scope; replay schemas require `--discover` verification via `influx_point_map.yaml`.
- **Verification**: Covered by `sim-adapter/tests/test_units_and_mapping.py`, `test_boptest_bridge.py`, and `test_influx_replay.py`.
