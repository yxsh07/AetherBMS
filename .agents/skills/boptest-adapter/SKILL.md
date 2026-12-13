---
name: boptest-adapter
description: Configures and runs the Python Simulation Adapter bridging IBPSA BOPTEST REST API (multizone_office_simple_air), local mock physics fallback, and schema-discovered 3-day InfluxDB historical replay to MQTT Sparkplug B and TimescaleDB. Use when setting up BOPTEST Docker, mapping simulation points, normalizing SI units, injecting demo faults, or inspecting data/influx_raw/.
---

# BOPTEST Physics Engine & InfluxDB Replay Adapter Skill

## Responsibilities

- Own all simulation and telemetry ingestion scripts inside `sim-adapter/` without touching `mobile-android/` or embedding simulation code inside `backend/`.
- Operate strictly against **IBPSA BOPTEST**, local `--mode mock-physics`, or read-only `--mode influx-replay` historical data — **never** against physical HVAC field controllers.
- Enforce **engineering unit normalization** at the adapter boundary (`K <-> °C`, `m3/s -> L/s`, `W -> kW`) before publishing to MQTT or writing to TimescaleDB.
- Maintain **Sparkplug B lifecycle semantics** (`NBIRTH`/`DBIRTH` on startup and MQTT Last Will and Testament `NDEATH` on abrupt drop) so the backend immediately marks stale data `STALE`.
- Perform **schema-agnostic discovery** on `data/influx_raw/` without ever guessing column names, tag keys, or units.

## Dependencies

- **Python 3.11+ Packages (`sim-adapter/requirements.txt` or `pyproject.toml`)**:
  - `httpx` (async BOPTEST REST client)
  - `aiomqtt` (Sparkplug B MQTT publisher & command subscriber)
  - `pyyaml` (point mapping loader/generator)
  - `pandas` or `polars` (CSV / InfluxDB export parser)
  - `psycopg[binary]` (`PostgreSQL COPY` bulk ingest for replay mode)
  - `pydantic>=2`
  - `pytest`, `pytest-asyncio`
- **External Simulation Service (for `--mode boptest`)**:
  - Local IBPSA `project1-boptest` Docker stack (`docker compose up -d web worker provision`) reachable at `BOPTEST_URL` (use `http://localhost:8001` or Docker network `http://boptest:80` when FastAPI occupies host port `8000`).

## Execution Steps

1. **Canonical Point Mapping (`sim-adapter/point_mapping.yaml`)**:
   - Map `multizone_office_simple_air` read points (`_y`) to canonical Virtual Hospital IDs:
     - `chi_reaTSup_y` (`K` -> `°C`) -> `ch01.chws_temp`
     - `chi_reaTRet_y` (`K` -> `°C`) -> `ch01.chwr_temp`
     - `chi_reaFloSup_y` (`m3/s` -> `L/s`) -> `ch01.chw_flow`
     - `chi_reaPChi_y` (`W` -> `kW`) -> `ch01.power_kw`
     - `chi_reaPPumDis_y` (`W` -> `kW`) -> `chwp01.power_kw`
     - `hvac_reaAhu_TSup_y` (`K` -> `°C`) -> `ahu01.sup_air_temp`
     - `hvac_reaAhu_TRet_y` (`K` -> `°C`) -> `ahu01.ret_air_temp`
     - `hvac_reaAhu_dp_sup_y` (`Pa`) -> `ahu01.static_press_pa`
     - `hvac_reaAhu_PFanSup_y` (`W` -> `kW`) -> `ahu01.fan_power_kw`
     - Zone temperatures, moist-air RH%, VAV dampers, and reheat valves for `cor` (Core OT/ICU), `nor` (North General ICU), `sou` (South NICU), `eas` (East BMT Isolation), and `wes` (West OPD/Ward).
   - Map writable overrides (`_u` + `_activate` pairs):
     - `hvac_oveAhu_TSupSet_u` (`°C` -> `K`) <-> `ahu01.sup_air_sp`
     - `hvac_oveAhu_dpSet_u` (`Pa`) <-> `ahu01.dp_sp`
     - `hvac_oveAhu_yFan_u` (`0..1`) <-> `ahu01.fan_spd_cmd`
     - `hvac_oveZonSup{Cor,Nor,Sou,Eas,Wes}_TZonCooSet_u` (`°C` -> `K`) <-> `zone_{cor,nor,sou,eas,wes}.cooling_sp`
     - `hvac_oveZonAct{Cor,Nor,Sou,Eas,Wes}_yDam_u` (`0..1`) <-> zone VAV damper overrides

2. **Unit Conversion Helpers (`sim-adapter/units.py`)**:
   - Implement `k_to_c(k: float) -> float` (`k - 273.15`), `c_to_k(c: float) -> float` (`c + 273.15`), `m3s_to_lps(m3s: float) -> float` (`m3s * 1000.0`), and `w_to_kw(w: float) -> float` (`w / 1000.0`).
   - Enforce conversion before publishing any telemetry payload and before sending any `POST /advance/{testid}` control overwrite.

3. **BOPTEST Co-Simulation Loop (`sim-adapter/boptest_bridge.py`)**:
   - Support `--mode boptest`, `--mode mock-physics`, and `--dry-run-steps N`, plus demo fault injection flags (`--inject-fault low-delta-t`, `--inject-fault nicu-rh`).
   - In `--mode boptest`:
     - Select test case: `POST /testcases/multizone_office_simple_air/select` -> store `testid`.
     - Initialize scenario: `PUT /scenario/{testid}` with `{"time_period": "peak_cool_day", "electricity_price": "dynamic"}`.
     - Set control step: `PUT /step/{testid}` with `{"step": 300}` (5-minute physics step advanced every 2–5 real seconds).
     - Configure MQTT LWT (`NDEATH`) before connecting; publish `NBIRTH` + `DBIRTH` on connect.
     - Per tick: apply active Priority 8 overrides from MQTT commands (`<point>_u` in SI units + `<point>_activate = 1`, or `_activate = 0` on relinquish), call `POST /advance/{testid}`, fetch `GET /kpi/{testid}` every 12 ticks, normalize telemetry to `°C`, `L/s`, `kW`, publish telemetry batch, and emit Command Confirmation ACK.
     - Always call `PUT /stop/{testid}` in `finally` / signal handlers so BOPTEST worker slots are released cleanly.

4. **3-Day Raw InfluxDB Discovery & Replay (`sim-adapter/influx_replay.py`)**:
   - **Never guess raw schema**: Run `--discover` on `data/influx_raw/` first (supporting InfluxDB annotated Flux CSV, plain CSV, and Line Protocol `.lp`/`.txt`).
   - Output detected measurements, tags, field keys, timestamp ranges, and sample values, and generate a draft `sim-adapter/influx_point_map.yaml` marking unmapped fields clearly for human review.
   - In `--mode influx-replay --speed <1|10|60>`, read the verified mapping, shift historical timestamps to `now()`, normalize units, and stream rows into TimescaleDB / MQTT.

## Verification & Tests

Run `pytest sim-adapter/tests/ -v` after any Python change in `sim-adapter/`:
- Unit conversion accuracy tests (`289.65 K -> 16.5 °C`, `16.5 °C -> 289.65 K`, `0.0184 m3/s -> 18.4 L/s`, `112000 W -> 112.0 kW`).
- BOPTEST overwrite payload tests verifying `<point>_u` Kelvin conversion and `_activate = 1` on override vs. `_activate = 0` on relinquish.
- `--mode mock-physics --dry-run-steps 5` execution test verifying normalized telemetry emission and `--inject-fault low-delta-t` behavior (`delta_t_c < 3.5`).
- InfluxDB `--discover` parser tests using synthetic annotated CSV, plain CSV, and Line Protocol fixtures (ensuring unknown fields remain explicitly unmapped rather than guessed).
- When BOPTEST Docker is active, verify `curl $BOPTEST_URL/version` and run `python -m sim_adapter.boptest_bridge --mode boptest --dry-run-steps 5`.
