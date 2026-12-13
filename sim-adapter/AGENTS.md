# `sim-adapter/` — Scoped Agent Guide

Read root [AGENTS.md](../AGENTS.md) and `.agents/skills/boptest-adapter/SKILL.md` before modifying simulation physics, unit conversions, MQTT payloads, or InfluxDB replay mappings.

---

## Module Structure

- `boptest_bridge.py` — Main async bridge (`BoptestSimulationBridge`) supporting `--mode boptest` (IBPSA `multizone_office_simple_air` over HTTP) and `--mode mock-physics` fallback, publishing telemetry + Sparkplug B lifecycle (`NBIRTH`/`DBIRTH`/`DDATA`/`NDEATH`) and consuming `bms/v1/commands/{site_id}`.
- `units.py` — Canonical unit normalizers (`K -> °C`, `m3/s -> L/s`, `W -> kW`) and reverse control converters (`°C -> K`) for BOPTEST `_u` / `_activate` inputs.
- `point_mapping.yaml` — Declarative BOPTEST telemetry and Priority 8 actuator mappings (`CH01_CHWS_SP`, `AHU01_SAT_SP`, etc.).
- `hospital_catalog.py` — Deterministic multi-floor zone/AHU/VAV/meter synthesis (`synthesize_multifloor_metrics`) coupled to BOPTEST/replay base physics.
- `influx_replay.py` — Read-only CSV / Annotated CSV / Line Protocol parser, `--discover` inspection report generator, playback speed controller (`1x`, `10x`, `60x`), and non-destructive `low-delta-t` fault injection.
- `influx_point_map.yaml` — Explicit schema-verified entity/point map built from real `data/influx_raw/` inspections.
- `mock_physics.py` — Standalone thermal plant fallback when BOPTEST container is offline.

---

## Non-Negotiable Rules Here

1. **Always Normalize SI Units**: Convert `K -> °C`, `m3/s -> L/s`, `W -> kW` before publishing MQTT or writing TimescaleDB. Convert `°C -> K` when sending `/advance/{testid}` control overwrites to BOPTEST.
2. **Never Guess Raw Dataset Schemas**: Inspect actual headers in `data/influx_raw/` with `--discover` before editing `influx_point_map.yaml`. Never modify, rename, or commit raw files in `data/influx_raw/`.
3. **Simulation-Only Operation**: Do NOT connect to physical BACnet/IP or Modbus devices.
4. **Contract Consistency**: Ensure MQTT payloads match `docs/contracts/mqtt_schemas.json`.

---

## Run & Test Commands

```bash
cd sim-adapter
python -m pytest tests -v

# Run mock-physics or BOPTEST bridge:
python -u boptest_bridge.py --mode mock-physics --tick-interval 2.5
python -u boptest_bridge.py --mode boptest --boptest-url http://localhost:8001 --tick-interval 3.0
```
