# Machine-Readable Contracts (`docs/contracts/`)

This directory holds version-controlled interface contracts connecting `backend/`, `sim-adapter/`, `web-2d-twin/`, and `mobile-android/`.

| Contract File | Purpose | Source of Truth / Check |
| :--- | :--- | :--- |
| [openapi.json](openapi.json) | FastAPI REST & `/ws/telemetry` schema snapshot | Exported from `backend/app/main.py` via `python docs/contracts/export_openapi.py --check` |
| [mqtt_schemas.json](mqtt_schemas.json) | Sparkplug B (`NBIRTH`, `DBIRTH`, `DDATA`, `NDEATH`) & `bms/v1/*` JSON schemas | Verified by CI JSON validation |
| [point_mapping.yaml](../../sim-adapter/point_mapping.yaml) | IBPSA BOPTEST telemetry & P8 control SI <-> canonical mappings | Validated YAML syntax & conversions (`K <-> °C`, `m3/s -> L/s`, `W -> kW`) |
| [influx_point_map.yaml](../../sim-adapter/influx_point_map.yaml) | Verified entity & point mapping derived from `data/influx_raw/` discovery | Read-only historical replay contract |

## Regenerating OpenAPI Contract

Whenever FastAPI Pydantic schemas or routes change in `backend/`, regenerate `openapi.json` and run CI verification:

```bash
python docs/contracts/export_openapi.py
python docs/contracts/export_openapi.py --check
```
