<div align="center">

# AetherBMS

**Full-Stack Cloud HVAC Building Management System, IBPSA BOPTEST Digital Twin, and Safe BACnet Control Platform**

[![AetherBMS CI](https://github.com/yxsh07/AetherBMS/actions/workflows/ci.yml/badge.svg)](https://github.com/yxsh07/AetherBMS/actions/workflows/ci.yml)
![Python](https://img.shields.io/badge/Python-3.11%2B-3776AB?logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-Async%20REST%20%2B%20WS-009688?logo=fastapi&logoColor=white)
![TimescaleDB](https://img.shields.io/badge/PostgreSQL%2016-TimescaleDB-FDB515?logo=postgresql&logoColor=black)
![Kotlin](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-7F52FF?logo=kotlin&logoColor=white)
![React](https://img.shields.io/badge/Web%20Twin-React%2018%20%2B%20React%20Flow-61DAFB?logo=react&logoColor=black)
![BOPTEST](https://img.shields.io/badge/Co--Simulation-IBPSA%20BOPTEST-1E88E5)
![Standards](https://img.shields.io/badge/Compliance-BACnet%20%7C%20ISA--101%20%7C%20ASHRAE%20170-2E7D32)

</div>

---

AetherBMS is a multi-floor hospital Building Management System unifying a **FastAPI + PostgreSQL 16 / TimescaleDB + Mosquitto Sparkplug B** cloud core, an **IBPSA BOPTEST** Modelica physics bridge (`multizone_office_simple_air` + schema-agnostic InfluxDB replay + local thermal fallback), a **React Flow + ECharts 2D Digital Twin**, and a **Kotlin + Jetpack Compose** field operations Android client.

The system is architected to solve three operational problems identified in commercial BMS deployments: **uncorrelated alarm storms**, **unsafe "last-write-wins" remote actuation**, and **split-brain workflows between SCADA supervision and offline plant-room CMMS**.

---

## Table of Contents

- [Market Research & Architectural Motivation](#market-research--architectural-motivation)
- [System Architecture & Dataflow](#system-architecture--dataflow)
- [Technical Implementation & Physics / KPI Equations](#technical-implementation--physics--kpi-equations)
  - [1. SI-to-Canonical Unit Normalization & Psychrometrics](#1-si-to-canonical-unit-normalization--psychrometrics)
  - [2. Chilled-Water Plant KPI Formulas](#2-chilled-water-plant-kpi-formulas)
  - [3. Deterministic HVAC Fault Detection & Diagnostics (FDD)](#3-deterministic-hvac-fault-detection--diagnostics-fdd)
  - [4. BACnet 16-Level Priority Arbitration & Closed-Loop Actuation](#4-bacnet-16-level-priority-arbitration--closed-loop-actuation)
  - [5. Semantic Asset Graph & Multi-Floor Scaling](#5-semantic-asset-graph--multi-floor-scaling)
  - [6. Unified TimescaleDB Schema & Offline CMMS Outbox](#6-unified-timescaledb-schema--offline-cmms-outbox)
- [Mobile & Digital Twin Operator Interfaces](#mobile--digital-twin-operator-interfaces)
- [Technology Stack](#technology-stack)
- [Repository Structure](#repository-structure)
- [One-Prompt Mentor Demo (For AI Coding Agents)](#one-prompt-mentor-demo-for-ai-coding-agents)
- [Reproducible Installation & Quick Start](#reproducible-installation--quick-start)
- [Usage Examples](#usage-examples)
- [Verified Implementation & Test Results](#verified-implementation--test-results)
- [Known Limitations & Engineering Boundaries](#known-limitations--engineering-boundaries)
- [Roadmap](#roadmap)
- [Contributing & Cross-Agent Workflow](#contributing--cross-agent-workflow)

---

## Market Research & Architectural Motivation

Before implementation, we evaluated seven commercial BMS and smart-building platforms across seven operational pillars documented in [Cloud HVAC BMS App Blueprint.pdf](Cloud%20HVAC%20BMS%20App%20Blueprint.pdf): **Smart Joules (DeJoule / JouleOps)**, **Siemens (Desigo CC / Building X)**, **Schneider Electric (EcoStruxure Building Operation)**, **Honeywell (Forge for Buildings)**, **Johnson Controls (OpenBlue / Metasys CIM)**, **ABB (Ability BuildingPro)**, and **Facilio (Connected Buildings)**.

<div align="center">
  <img src="docs/images/market-capability-matrix.png" alt="Competitive capability matrix across 7 commercial HVAC and BMS platforms" width="760"/>
</div>

### Five Structural Market Gaps Addressed by AetherBMS

| Market Gap | Incumbent Behavior | AetherBMS Solution |
| :--- | :--- | :--- |
| **1. Alarm Fatigue & Fault Storms** | Flat point alerts flood operators with cascading downstream room alarms during a single upstream plant trip. | Topological **Brick Schema parent-child BFS traversal** (`equipment_edges`) suppresses correlated child alarms under a single upstream **Root-Cause Card**. |
| **2. Split-Brain SCADA vs. CMMS** | Separate apps for live supervisory control (e.g., *DeJoule*, *OpenBlue*) vs. field maintenance (*JouleOps*, *Metasys CIM*, third-party CMMS). | Single **role-adaptive Android client** switching seamlessly by JWT RBAC (`Mechanic`, `Plant Engineer`, `Facility Admin`, `Super Admin`). |
| **3. Cluttered UI & Dead-Signal Dropouts** | Bright green pumps, vivid blue pipes, and browser HTML5 wrappers that fail inside basements without cellular coverage. | **ANSI/ISA-101 calm slate UI** with Sparkplug B freshness badges (`LIVE` vs. `STALE`), redundant shape+color alarm glyphs, and a **Room SQLite CMMS outbox** that blocks remote actuation offline. |
| **4. Raw Telemetry Normalization Bottleneck** | Raw BMS/InfluxDB exports arrive with heterogeneous headers (`otpnltemp`, `chlwtdelta`, `b2kw`) lacking parent context. | Schema-agnostic `--discover` inspection pipeline + explicit YAML contract mapping (`influx_point_map.yaml`) before TimescaleDB ingestion. |
| **5. Healthcare & Humid Climate Blind Spots** | Western office templates omit monsoon latent dehumidification ceilings and Indian NABH / ASHRAE 170 clinical bounds. | Built-in **ASHRAE 170 / NABH** space envelopes (`30–60% RH`, tighter `45–60% RH` NICU, `+5` to `+22 Pa` OT cleanroom DP tracking) and Low $\Delta T$ diagnostics. |

---

## System Architecture & Dataflow

AetherBMS decouples client applications and FDD analytics from simulation physics and field protocols across four independent layers:

<div align="center">
  <img src="docs/images/system-architecture-blueprint.png" alt="AetherBMS Full-Stack System Architecture Blueprint" width="840"/>
</div>

### End-to-End Subsystem Topology

```mermaid
flowchart TD
    subgraph ClientLayer ["Operator & Digital Twin Layer"]
        AND["Android App (Kotlin + Jetpack Compose)<br/>Ktor REST/WS + Room CMMS Outbox"]
        WEB["Web 2D Twin (React 18 + Vite)<br/>@xyflow/react + Apache ECharts"]
    end

    subgraph CloudCore ["Cloud Backend Layer (Docker)"]
        API["FastAPI Server (uvicorn)<br/>JWT RBAC · Audit CSV/XLSX · /ws/telemetry"]
        PRIO["BACnet 16-Level Priority Arbiter<br/>30s Auto-Relinquish Sweeper"]
        FDD["Deterministic FDD & Clustering Engine<br/>KPIs + Brick Graph Root-Cause BFS"]
        PG[("PostgreSQL 16 + TimescaleDB<br/>Relational Catalog + telemetry Hypertable<br/>telemetry_5m Continuous Aggregate")]
    end

    subgraph BrokerEdge ["Messaging & Co-Simulation Adapter"]
        MQTT["Eclipse Mosquitto 2<br/>Sparkplug B (NBIRTH/DBIRTH/DDATA/NDEATH)<br/>bms/v1/telemetry · bms/v1/commands · acks"]
        SIM["sim-adapter/ (Python 3.11+)<br/>units.py · hospital_catalog.py"]
    end

    subgraph PhysicsData ["Simulation & Historical Sources"]
        BOP["IBPSA BOPTEST Container<br/>multizone_office_simple_air (FMU)"]
        MOCK["MockPhysicsModel<br/>Local Thermal Fallback"]
        INF["data/influx_raw/<br/>Read-Only Historical Replay (1x/10x/60x)"]
    end

    AND <-->|"HTTPS REST + /ws/telemetry (JWT)"| API
    WEB <-->|"HTTP REST + /ws/telemetry (JWT)"| API
    API <--> PRIO
    API <--> FDD
    PRIO --> PG
    FDD <--> PG
    API <-->|"aiomqtt (QoS 0/1)"| MQTT
    MQTT <--> SIM
    SIM <-->|"HTTP /advance (SI: K, m3/s, W)"| BOP
    SIM <-->|"--mode mock-physics"| MOCK
    INF -.->|"--mode influx-replay (COPY / MQTT)"| SIM
```

### Closed-Loop Priority 8 Setpoint Sequence

```mermaid
sequenceDiagram
    actor Eng as "Plant Engineer (Android / Web)"
    participant API as "FastAPI Backend + TimescaleDB"
    participant MQTT as "Mosquitto Broker"
    participant Bridge as "sim-adapter (boptest_bridge.py)"
    participant BOP as "BOPTEST Worker (Modelica FMU)"

    Eng->>API: "POST /api/v1/points/AHU01_SAT_SP/override<br/>(target=13.2°C, expiry=60m, PIN verified)"
    API->>API: "Validate RBAC + P1–P6 Lock + Bounds [12.0, 17.5]<br/>Write Slot 8 & Immutable AuditLog"
    API->>MQTT: "Publish bms/v1/commands/hospital01<br/>{point_id: AHU01_SAT_SP, activate: 1, value: 13.2}"
    API-->>Eng: "200 OK CommandAckResponseDto"
    MQTT->>Bridge: "Deliver command to handle_command_message()"
    Bridge->>Bridge: "denormalize_to_si(13.2°C, 'k_to_c') -> 286.35 K"
    Bridge->>BOP: "POST /advance/{testid}<br/>{hvac_oveAhu_TSupSet_u: 286.35, _activate: 1}"
    BOP-->>Bridge: "200 OK {hvac_reaAhu_TSup_y: 286.40 K, ...}"
    Bridge->>Bridge: "normalize_to_canonical(286.40 K) -> 13.25°C"
    Bridge->>MQTT: "Publish bms/v1/telemetry/hospital01 + acks"
    MQTT->>API: "Ingest telemetry -> TimescaleDB + FDD + /ws/telemetry"
    API-->>Eng: "Push live BuildingSnapshotDto (Manual P8, 13.25°C)"
```

---

## Technical Implementation & Physics / KPI Equations

### 1. SI-to-Canonical Unit Normalization & Psychrometrics

Implemented in [`sim-adapter/units.py`](sim-adapter/units.py) and [`sim-adapter/boptest_bridge.py`](sim-adapter/boptest_bridge.py):

- **Telemetry Ingestion (SI $\rightarrow$ Canonical Engineering Units)**:
  - Temperature: $T_{\text{°C}} = T_{\text{K}} - 273.15$
  - Chilled-water flow rate: $\dot{V}_{\text{L/s}} = \dot{V}_{\text{m}^3/\text{s}} \times 1000$
  - Electrical / thermal power: $P_{\text{kW}} = \frac{P_{\text{W}}}{1000}$
  - Actuators / dampers: $\%\ = \text{fraction} \times 100$ (when fraction $\le 1.0$)
- **Control Overwrites (Canonical $\rightarrow$ BOPTEST SI)**:
  - Temperature setpoints sent to `POST /advance/{testid}` invert cleanly: $T_{\text{K}} = T_{\text{°C}} + 273.15$.
- **Zone Relative Humidity Derivation** (`normalize_measurements`):
  When a BOPTEST test case omits direct zone `RHZon_y`, zone relative humidity is estimated from the cooling coil dewpoint ($T_{\text{dp}} = \min(T_{\text{SA}}, 14.0\,^\circ\text{C})$) using the Magnus saturation vapor pressure formulation:

$$e_s(T) = \exp\!\left(\frac{17.625 \cdot T}{243.04 + T}\right), \qquad \text{RH}(\%) = \text{clamp}\!\left(100 \cdot \frac{e_s(T_{\text{dp}})}{e_s(T_{\text{zone}})},\ 20.0,\ 95.0\right)$$

### 2. Chilled-Water Plant KPI Formulas

Implemented in `compute_plant_kpis()` inside [`backend/app/services/fdd_engine.py`](backend/app/services/fdd_engine.py) using specific heat capacity of water $c_p = 4.186\ \text{kJ/(kg}\cdot\text{K)}$ ($\approx 1\ \text{kg/L}$) and $1\ \text{TR} = 3.517\ \text{kW}_{\text{th}}$:

$$\Delta T_{\text{CHW}} = T_{\text{CHWR}} - T_{\text{CHWS}}$$

$$Q_{\text{cool}}\ (\text{kW}) = \max\!\left(0,\ \dot{V}_{\text{CHW}}\ (\text{L/s}) \times 4.186 \times \Delta T_{\text{CHW}}\right), \qquad \text{Cooling Load}\ (\text{TR}) = \frac{Q_{\text{cool}}}{3.517}$$

When $\text{Cooling Load} > 5.0\ \text{TR}$ and $P_{\text{chiller}} > 0\ \text{kW}$ (preventing division-by-zero noise at standby):

$$\text{COP} = \frac{Q_{\text{cool}}}{P_{\text{chiller}}}, \qquad \text{Specific Power}\ (\text{kW/TR}) = \frac{P_{\text{chiller}}}{\text{Cooling Load}\ (\text{TR})}$$

Chiller percentage load displayed in `ChillerDto` is normalized against a nominal $145.0\ \text{TR}$ plant design capacity (`min(100, max(0, round((TR / 145.0) * 100)))`).

### 3. Deterministic HVAC Fault Detection & Diagnostics (FDD)

<div align="center">
  <img src="docs/images/fdd-thresholds-nabh.png" alt="Chiller specific power kW/TR ranges and ASHRAE 170 NABH humidity and ACH compliance envelopes" width="760"/>
</div>

`FddEngine.evaluate_batch()` evaluates five deterministic diagnostic rules on every incoming MQTT telemetry batch:

| Fault Rule | Alarm ID / Priority | Trigger Logic (Verified in `fdd_engine.py`) | Suppression Behavior |
| :--- | :--- | :--- | :--- |
| **Low Delta-T Syndrome** | `ALM-CH01-LOW-DT` (`P2`) | $\Delta T_{\text{CHW}} < 3.5\,^\circ\text{C}$ **and** $\text{Cooling Load} > 10.0\ \text{TR}$ for **3 consecutive steps** | Root cause (`allow_suppression = False`) |
| **Chiller Efficiency Drift** | `ALM-CH01-EFF-DRIFT` (`P3`) | $\text{Cooling Load} > 5.0\ \text{TR}$ **and** ($\text{COP} < 0.85 \times \text{COP}_{\text{rated}}$ **or** $\text{kW/TR} > 1.35$) for **3 steps** | Suppressed if upstream P1/P2 active |
| **Clinical Envelope Breach** | `ALM-ZONE-<id>-ENV` (`P1`/`P2`) | Zone temp or RH outside `spaces` bounds; escalates to **P1 Critical** if `SOUTH_NICU` RH breaches `45–60%`, `CORE_OT` exceeds `max+0.8°C` or `max+4% RH`, or any zone exceeds `+1.5°C` / `+4% RH` | Suppressed if parent AHU/Chiller holds active P1/P2 fault |
| **Simultaneous Heat/Cool** | `ALM-ZONE-<id>-SIMHC` (`P3`) | `AHU01_CCV_CMD > 20%` **and** `zone.reheat > 20%` concurrently | Suppressed if upstream P1/P2 active |
| **Utilities & Cleanroom DP** | `ALM-TANK-0x-LOW` (`P2`), `ALM-OT-0x-DP` (`P1`) | Water tank reserve `< 25.0%` (`P2`) or surgical OT cleanroom differential pressure `< +5.0 Pa` (`P1`) | Tanks root-cause; OT DP clusters upstream |

### 4. BACnet 16-Level Priority Arbitration & Closed-Loop Actuation

<div align="center">
  <img src="docs/images/bacnet-priority-array-diagram.png" alt="BACnet 16-level priority arbitration hierarchy and 7-step override/relinquish sequence" width="720"/>
</div>

Implemented in [`backend/app/services/priority_array.py`](backend/app/services/priority_array.py):

1. **Priorities `1–6` Locked Read-Only**: Life safety (`P1`–`P2`), site interlocks (`P3`–`P4`), critical equipment (`P5`), and minimum on/off lock (`P6`) return `HTTP 403 Forbidden` if targeted by any write or relinquish, and write an immutable `REJECTED_PRIORITY_WRITE` audit log. Any active slot `1..6` also blocks lower overrides (`HTTP 409 Conflict`).
2. **Role-Gated Priority `8` Manual Overrides**: Only `engineer`, `admin`, and `super_admin` may issue overrides (`mechanic` receives `HTTP 403` + `REJECTED_RBAC_OVERRIDE` audit record). Requests must pass PIN/biometric verification (`pin_verified=true`) and specify a bounded timer `auto_relinquish_minutes` in `[1, 240]` (`HTTP 422` otherwise).
3. **`NULL` Relinquishment & Auto-Expiry**: Relinquishing sets slot `8` to `None` (`NULL`) and recomputes `present_value` from the lowest remaining occupied slot (`1..16`), falling back to `relinquish_default` (`17`). `_expiry_sweep_loop()` runs every `30s` (`EXPIRY_SWEEP_INTERVAL_SECONDS`) to auto-relinquish expired `P8` slots and push updated state over MQTT and `/ws/telemetry`.

### 5. Semantic Asset Graph & Multi-Floor Scaling

All assets follow **Brick Schema** classes and directed `equipment_edges` (`feeds`, `hasPart`) combined with **Project Haystack** tags across **15 hospital levels**:

- **Central Plant & Basements**: `PLANT` (`CH-01..04`, `CHWP-01..05`, condenser pumps, cooling towers, `HP-01`), `B2` (LT panel & water tank vaults), `B1` (MRI/Radiology, CSSD sterile storage)
- **Clinical & Surgical Levels**: `GF` (Emergency/OPD), `1F` (BOPTEST 5-zone clinical block: `CORE_OT`, `NORTH_ICU`, `SOUTH_NICU`, `EAST_BMT`, `WEST_OPD`), `2F` (Cardiac OTs & Cath Lab), `3F` (Neuro/Ortho OTs & PACU), `4F` (Oncology/BMT), `5F`–`9F` (Specialty & General Inpatient Wards), `10F` (Dialysis/Labs), `11F` (Admin & Roof AHU)

In `--mode boptest`, `sim-adapter` couples live physics from BOPTEST `multizone_office_simple_air` ($1{,}662.66\ \text{m}^2$ across 5 zones, `300s` control step) into `hospital_catalog.py` for multi-floor telemetry and routes upper-floor master AHU/Chiller overrides back to BOPTEST inputs.

### 6. Unified TimescaleDB Schema & Offline CMMS Outbox

- **Single PostgreSQL 16 + TimescaleDB Database** (`backend/app/db/init.sql`, `models.py`): Stores both relational entities (`users`, `floors`, `sites`, `spaces`, `equipment`, `equipment_edges`, `points`, `alarms`, `work_orders`, `pm_logs`, `attendance_logs`, `audit_logs`) and the `telemetry` hypertable (`PRIMARY KEY (time, point_id)`) backed by the `telemetry_5m` 5-minute continuous aggregate (`bucket`, `avg_value`, `min_value`, `max_value`, `last_value`).
- **Mobile Offline Safety Boundary**: Android Room SQLite (`OfflineDatabase.kt`) persists `CachedSnapshotEntity`, `PendingTicketEntity`, `PendingPmLogEntity`, and `PendingAckEntity` synced via `OutboxSyncWorker.kt`. Equipment override and relinquish commands **never** enqueue offline; any `OFFLINE` or Sparkplug `NDEATH` (`STALE`) state disables remote actuation immediately.

---

## Mobile & Digital Twin Operator Interfaces

| RBAC Operator Sign-In | Multi-Floor Asset Inventory (`4F`) | Clinical CAD Floorplan (`2F`) | Illustrated Plant P&ID (`1F`) | Field Ops & Audit Report Export |
| :---: | :---: | :---: | :---: | :---: |
| ![RBAC Login](docs/screenshots/android-rbac-login.jpg) | ![Multi-Floor Assets](docs/screenshots/android-overview-live.jpg) | ![Floorplan CAD](docs/screenshots/android-floorplan-cad.jpg) | ![Plant P&ID](docs/screenshots/android-plant-pid.jpg) | ![Field Ops Audit](docs/screenshots/android-fieldops-audit.jpg) |

Key operator capabilities across Android and the Web 2D Twin (`web-2d-twin/`):
- **Role-Based Access & PIN Verification**: JWT sign-in across 4 RBAC roles with locked controls displayed clearly for `Mechanic` (`Engineer Role Required`) and 4-digit PIN modal + expiry selector (`30m` / `1h` / `4h`) for `Plant Engineer` / `Facility Admin`.
- **Interactive CAD Floorplans & P&IDs**: Proportional architectural floorplans across all 15 levels (`PLANT`, `B2`–`B1`, `GF`, `1F`–`11F`) in both Compose `Canvas` and `@xyflow/react` + Apache ECharts.
- **Compliance Audit Reports**: One-tap download/share of formatted Facility Compliance Audit Reports as **CSV** or **2-sheet OpenXML `.xlsx`** (`Audit Report` executive summary + `Audit Trail` ledger) via `GET /api/v1/audit-logs/export?format=csv|xlsx` and offline-capable Android `AuditReportExporter.kt`.

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend & Messaging** | Python 3.11+, FastAPI, Uvicorn, Pydantic v2, SQLAlchemy 2.x async (`asyncpg` / `aiosqlite`), Alembic, `python-jose` (HS256 JWT), `bcrypt`, `aiomqtt`, Eclipse Mosquitto 2 (Sparkplug B), PostgreSQL 16 + TimescaleDB |
| **Simulation & Data Replay** | IBPSA BOPTEST (`multizone_office_simple_air` Docker web/worker/Redis/MinIO), `httpx`, `pandas`, `pyyaml`, `psycopg` |
| **Android Client** | Kotlin (`2.4.21`), Jetpack Compose + Material 3, Navigation Compose, Ktor 3.1.3 (OkHttp + WebSockets + `kotlinx.serialization`), AndroidX Room (`2.7.0` + KSP), WorkManager, Vico Compose (`2.1.2`), DataStore Preferences, AndroidX Biometric, AGP `9.1.1` / Gradle `9.3.1` |
| **Web 2D Simulation Twin** | React 18.3, TypeScript 5.7, Vite 6.0, Tailwind CSS, `@xyflow/react` 12.4, Apache ECharts 5.6, `lucide-react` |
| **DevOps, Contracts & Tooling** | Docker Compose v2, GitHub Actions CI, OpenAPI JSON & MQTT JSON Schemas, Graphify knowledge graph (`graphify-out/`), Repomix (`repomix.config.json`) |

---

## Repository Structure

```text
AetherBMS/
├── AGENTS.md                        # Canonical cross-agent safety & architecture rules
├── CLAUDE.md                        # Claude Code shim (@AGENTS.md)
├── GEMINI.md                        # Antigravity / Gemini workspace contract
├── docker-compose.yml               # TimescaleDB PG16, Mosquitto 2, FastAPI backend
├── repomix.config.json              # Scoped bundle config (excludes data/, .venv/, node_modules/)
├── .env.example                     # Sanitized backend / sim-adapter / web env template
├── .github/
│   ├── pull_request_template.md     # Safety, contract & verification PR checklist
│   └── workflows/ci.yml             # 5-job GitHub Actions CI pipeline
├── .agents/skills/                  # Domain workflow skills (backend, boptest, android, e2e)
├── backend/                         # FastAPI REST/WS, BACnet priority, FDD, TimescaleDB models
│   ├── alembic/                     # Schema revisions (0001_initial_schema, 0002_multifloor_hospital)
│   ├── app/                         # api/, core/, db/, schemas/, services/, main.py
│   └── tests/                       # 16 isolated async pytest specs
├── sim-adapter/                     # IBPSA BOPTEST bridge, InfluxDB replay & mock-physics fallback
│   ├── boptest_bridge.py            # Async BOPTEST/mock <-> MQTT Sparkplug B loop
│   ├── influx_replay.py             # Discovery + 1x/10x/60x replay + non-destructive fault flag
│   ├── hospital_catalog.py          # 15-level KMSSH hospital catalog & thermal coupling
│   ├── units.py                     # SI <-> canonical engineering converters
│   ├── point_mapping.yaml           # Verified BOPTEST _y/_u/_activate mappings
│   ├── influx_point_map.yaml        # Discovered InfluxDB entity/floor map
│   └── tests/                       # 10 standalone pytest specs
├── mobile-android/                  # Kotlin + Jetpack Compose field & plant operator client
│   ├── app/src/main/java/com/example/
│   │   ├── data/                    # HybridBmsRepository, RemoteHospitalBmsRepository, Mock
│   │   ├── local/                   # Room OfflineDatabase, OutboxSyncWorker, AuditReportExporter
│   │   ├── network/                 # KtorAetherBmsClient (REST + WS backoff), DTOs
│   │   ├── ui/                      # Login, Overview, CAD Floorplan, Plant P&ID, Alarms, FieldOps
│   │   └── viewmodel/               # BmsViewModel StateFlow coordinator
│   └── app/src/test/                # 11 JUnit / Robolectric unit tests
├── web-2d-twin/                     # React Flow + ECharts 2D multi-floor simulation twin
├── docs/
│   ├── adr/                         # Architecture Decision Records (0000–0004)
│   ├── contracts/                   # Exported openapi.json + mqtt_schemas.json + checker
│   ├── images/                      # Architectural & analytical figures from blueprint PDF
│   ├── screenshots/                 # Android runtime screenshots
│   ├── specs/                       # Spec-driven development templates
│   └── kmssh_full_hospital_catalog.md
└── graphify-out/                    # Pre-built AST knowledge graph (GRAPH_REPORT.md, graph.json)
```

---

## One-Prompt Mentor Demo (For AI Coding Agents)

When opening a fresh clone in **Antigravity**, **Codex CLI**, or **Claude Code**, the agent automatically reads [`AGENTS.md`](AGENTS.md) (or [`CLAUDE.md`](CLAUDE.md) / [`GEMINI.md`](GEMINI.md)) and discovers the full setup workflow in [`.agents/skills/prototype-bootstrap-and-demo/SKILL.md`](.agents/skills/prototype-bootstrap-and-demo/SKILL.md).

Paste this single prompt to let the agent install missing dependencies (including IBPSA BOPTEST and the `Pixel_8_API_34` Android emulator headlessly) and start the complete mentor demo stack:

```text
Follow AGENTS.md and .agents/skills/prototype-bootstrap-and-demo/SKILL.md to install all missing prototype dependencies (Docker TimescaleDB/Mosquitto/FastAPI, IBPSA BOPTEST on port 8001, sim-adapter/.venv, web-2d-twin, and the headless Pixel_8_API_34 Android emulator with AetherBMS debug APK installed), start every service, verify /health is LIVE, and return the Web 2D Twin URL, Android emulator status, and demo login credentials so I can demo the live prototype to my mentor.
```

---

## Reproducible Installation & Quick Start

### Prerequisites

- **Docker Engine + Docker Compose v2**
- **Python 3.11+** (verified locally on `3.14.2` and in CI on `3.11`)
- **Node.js 20+** (verified on `v22` / `v24`)
- **JDK 21** + Android SDK Command-Line Tools (`sdkmanager` / `avdmanager`)
- Hardware virtualization enabled on host (`WHPX`/Hyper-V on Windows, `KVM` on Linux, or `arm64-v8a` image on Apple Silicon)

### 1. Configure Environment & Start Cloud Infrastructure

```bash
git clone https://github.com/yxsh07/AetherBMS.git
cd AetherBMS
cp .env.example .env
docker compose up -d --build
```

Verify the FastAPI health probe:
```bash
curl http://localhost:8000/health
# Expected: {"status":"ok","mqtt_connected":true,"ws_clients":0}
```
*(Backend ports `8000` and `8080` are both mapped to container port `8000`; Swagger UI is served at `http://localhost:8000/docs`.)*

### 2. Install & Run IBPSA BOPTEST + Simulation Adapter (`sim-adapter/`)

Create the Python virtual environment:
```bash
python -m venv sim-adapter/.venv
# Linux/macOS: source sim-adapter/.venv/bin/activate
# Windows PowerShell: sim-adapter\.venv\Scripts\Activate.ps1
pip install -r sim-adapter/requirements.txt
```

**Option A — Full IBPSA BOPTEST Modelica Physics (Port `8001`, Zero Collision with FastAPI `:8000`):**
Clone upstream BOPTEST into `boptest-upstream/` (gitignored) and remap its `web` service from `8000` to `8001`:
```bash
git clone https://github.com/ibpsa/project1-boptest.git boptest-upstream
cat << 'EOF' > boptest-upstream/docker-compose.override.yml
services:
  web:
    ports: !override
      - "8001:8000"
EOF
cd boptest-upstream
docker compose up -d web worker provision
cd ..
curl http://localhost:8001/testcases
```
Start the live BOPTEST co-simulation bridge (`multizone_office_simple_air`):
```bash
python -u sim-adapter/boptest_bridge.py --mode boptest --boptest-url http://localhost:8001 --tick-interval 3.0
```
*(Note: First-time initialization of the BOPTEST `peak_cool_day` scenario executes a 7-day Modelica FMU warmup (`604800s`), taking ~2.5–3 minutes before `POST /advance/{testid}` steps begin publishing live telemetry.)*

**Option B — Standalone Local Physics (Instant Zero-Container Fallback):**
```bash
python -u sim-adapter/boptest_bridge.py --mode mock-physics --tick-interval 2.5
```

### 3. Start the Web 2D Digital Twin (`web-2d-twin/`)

```bash
cd web-2d-twin
npm ci
npm run dev
# Open http://localhost:5173 (override backend host via VITE_API_BASE_URL if not :8000)
```

### 4. Headless Android Emulator Setup (`Pixel_8_API_34`) & APK Install

AI coding agents (or teammates without opening Android Studio GUI) can provision the exact prototype emulator (`Pixel_8_API_34` — Android 14 / API 34, `google_apis`, `x86_64`, `pixel_8`, 2 GB RAM) non-interactively via Android SDK CLI tools:

```bash
# 1. Accept SDK licenses and install required packages + reference system image
#    (Use system-images;android-34;google_apis;arm64-v8a on Apple Silicon Macs)
yes | sdkmanager --licenses
sdkmanager "platform-tools" "emulator" "platforms;android-36" "build-tools;36.0.0" "system-images;android-34;google_apis;x86_64"

# 2. Create the Pixel_8_API_34 virtual device
echo "no" | avdmanager create avd --force -n Pixel_8_API_34 -k "system-images;android-34;google_apis;x86_64" --device "pixel_8"

# 3. Boot emulator in the background (Windows PowerShell / Linux-macOS)
# PowerShell: Start-Process "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -ArgumentList "-avd","Pixel_8_API_34","-no-snapshot-load"
# Bash:       nohup emulator -avd Pixel_8_API_34 -no-snapshot-load >/tmp/emulator.log 2>&1 &
adb wait-for-device
adb shell getprop sys.boot_completed   # wait until 1

# 4. Generate disposable debug.keystore if absent, install & launch APK
cd mobile-android
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -v -keystore debug.keystore \
    -alias androiddebugkey -storepass android -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi
./gradlew installDebug --no-daemon
adb shell monkey -p com.aistudio.aetherbms.hxkprv -c android.intent.category.LAUNCHER 1
```
On Android Emulator, configure Server URL to `http://10.0.2.2:8000` (or `:8080` if host port `8000` is occupied) in the Sign-In settings dialog.

**Seeded Demo Accounts (`backend/app/db/seed.py`, password: `demo-pass`, operator PIN: `1234`)**:

| Role | Email | Capabilities Enforced Server-Side |
| :--- | :--- | :--- |
| `mechanic` | `mechanic@hospital.demo` | Read-only plant/zone telemetry; Field Ops tickets, PM logs, attendance; P8 override blocked (`HTTP 403`) |
| `engineer` | `engineer@hospital.demo` | All above + bounded Priority 8 overrides & relinquishments, alarm ack, CSV/XLSX audit export |
| `admin` | `admin@hospital.demo` | Full plant control, alarm/audit administration |
| `super_admin` | `superadmin@hospital.demo` | Global priority & diagnostic permissions |

---

## Usage Examples

### REST API: Authenticate, Override Setpoint at Priority 8, Export Written Audit Report

```bash
# 1. Obtain RBAC JWT
TOKEN=$(curl -s -X POST http://localhost:8000/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"engineer@hospital.demo","password":"demo-pass"}' | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")

# 2. Priority 1-6 writes are strictly rejected (HTTP 403)
curl -i -X POST http://localhost:8000/api/v1/points/AHU01_SAT_SP/override \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"priority_level":5,"target_value":13.0,"auto_relinquish_minutes":30,"pin_verified":true}'

# 3. Issue bounded Priority 8 override (propagates to BOPTEST as 286.35 K)
curl -X POST http://localhost:8000/api/v1/points/AHU01_SAT_SP/override \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"priority_level":8,"target_value":13.2,"auto_relinquish_minutes":30,"pin_verified":true}'

# 4. Relinquish Priority 8 back to P12/Schedule
curl -X POST http://localhost:8000/api/v1/points/AHU01_SAT_SP/relinquish \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"priority_level":8}'

# 5. Export formatted 2-sheet Excel Compliance Audit Report
curl -s -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8000/api/v1/audit-logs/export?format=xlsx" -o aetherbms_audit_report.xlsx
```

### Simulation Fault Injection & Historical InfluxDB Discovery/Replay

```bash
# Inject deterministic Low Delta-T Syndrome fault (<3.5°C ΔT) in mock physics
python -u sim-adapter/boptest_bridge.py --mode mock-physics --inject-fault low-delta-t --tick-interval 2.5

# Discover headers, measurements, and units in raw InfluxDB exports without altering source files
python sim-adapter/influx_replay.py --discover --data-dir data/influx_raw

# Replay historical dataset shifted to current UTC timestamps at 10x speed with Low Delta-T demo fault
python sim-adapter/influx_replay.py --data-dir data/influx_raw --speed 10x --inject-fault low-delta-t
```

### Run All Verification Suites Locally

```bash
cd backend && python -m pytest tests -v && cd ..
python docs/contracts/export_openapi.py --check
cd sim-adapter && python -m pytest tests -v && cd ..
cd web-2d-twin && npm ci && npx tsc --noEmit && npm run build && cd ..
cd mobile-android && ./gradlew testDebugUnitTest compileDebugKotlin --no-daemon
```

---

## Verified Implementation & Test Results

All metrics below are directly measured from this repository and live runs (never extrapolated):

| Verification Surface | Observed Result | Scope & Evidence |
| :--- | :--- | :--- |
| **Backend Automated Suite** | **16 / 16 passed** (`23.00s` local, `40s` CI job) | Isolated SQLite (`aiosqlite`) + `MQTT_ENABLED=false` covering RBAC, P1–P6 `403`, P8 expiry & auto-relinquish, Low $\Delta T$ 3-step trigger, root-cause suppression, 15-level snapshots, Sparkplug `NDEATH`, and `/ws/telemetry` JWT check (`backend/tests/`). |
| **Simulation Adapter Suite** | **10 / 10 passed** (`1.20s` local, `19s` CI job) | Unit normalization (`K <-> °C`, `m3/s -> L/s`, `W -> kW`), BOPTEST HTTP lifecycle & `_activate` payload generation, mock physics fallback, InfluxDB parser/replay, and multi-floor catalog mapping (`sim-adapter/tests/`). |
| **Android Build & Tests** | **`BUILD SUCCESSFUL`** (11 `@Test` cases, `3m26s` CI) | Ktor REST/WS serialization, Room safety invariant checks (zero offline actuation), multi-floor DTOs, CSV/XLSX `AuditReportExporter`, Kotlin `compileDebugKotlin` on Java 21 / `compileSdk 36`. |
| **Web 2D Twin Build** | **0 TypeScript / Vite errors** (`2,173` modules, `22s` CI) | `tsc -b` + `vite build` production bundle (`web-2d-twin/`). |
| **OpenAPI & Contract Hygiene** | **Exact match** (`8s` CI job) | `export_openapi.py --check` matches `docs/contracts/openapi.json`; JSON/YAML schemas valid; zero tracked files `> 10 MB`. |
| **Real Dataset Schema Audit** | **571 `components` · 1,949 `device` entities** | Inspected `data/influx_raw/kmssh-nas_raw_influx_2026-07-12_to_2026-07-14/`: 4 chillers, 5 CHW pumps, 4 condenser pumps, 4 cooling towers, 5 water tanks, 9 OT panels, 53 AHUs/FAHUs, 121 VAV/FCUs ([catalog](docs/kmssh_full_hospital_catalog.md)). |
| **Live End-to-End Closed-Loop Proof** | **Android UI $\rightarrow$ BOPTEST FMU verified** | P8 override on `AHU01_SAT_SP` (`13.2°C`) from `emulator-5554` propagated through FastAPI $\rightarrow$ MQTT $\rightarrow$ `boptest_bridge.py` $\rightarrow$ BOPTEST `POST /advance` (`hvac_oveAhu_TSupSet_u = 286.35 K`, `_activate = 1`), shifting simulated `hvac_reaAhu_TSup_y` to `286.4037 K` (`13.2537°C`) and reverting on relinquish (`_activate = 0`). |

---

## Known Limitations & Engineering Boundaries

- **Single Thermal Physics Core Mapped Multi-Floor**: IBPSA BOPTEST `multizone_office_simple_air` simulates five coupled thermal zones mapped to Floor `1F`. Levels `PLANT`, `B2`–`B1`, `GF`, and `2F`–`11F` derive thermally coupled floor/meter trajectories in `sim-adapter/hospital_catalog.py` or replay recorded hospital series via `--mode influx-replay`.
- **Derived Clinical Pressurization Overlay**: Cleanroom positive/negative pressures (`+20 Pa` OT, `+15 Pa` BMT Isolation, `+5 Pa` ICU/NICU) are tracked as clinical overlays in `Space` and cleanroom points (`OT-01..09.dp1`) rather than solved by a multi-zone Contam airflow network inside `multizone_office_simple_air`.
- **Cold BOPTEST FMU Warmup Latency**: Initializing BOPTEST `peak_cool_day` performs a 7-day Modelica simulation warmup (`604800s`), taking ~2.5–3 minutes on local Docker workers before `POST /advance` ticks begin; upstream BOPTEST worker idle timeouts require restarting the bridge process.
- **Simulation-Only Boundary**: No physical BACnet/IP (`47808/UDP`) or Modbus TCP field-bus driver is enabled. Do not attach physical plant controllers without hardware commissioning and safety sign-off.
- **Full-Stack Docker CI Not Yet Coupled**: GitHub Actions verifies backend unit/API specs on isolated SQLite (`aiosqlite`) plus contract checks rather than spinning up live TimescaleDB + Mosquitto + BOPTEST Docker containers on CI runners.

---

## Roadmap

- Upgrade primary BOPTEST coupling option to `multizone_office_complex_air` (multi-AHU water-cooled central plant).
- Add a sandboxed **BACnet/SC / Modbus Edge Container** (`bacpypes3`) implementing the identical `bms/v1/commands` & Sparkplug B contract documented in [`docs/contracts/mqtt_schemas.json`](docs/contracts/mqtt_schemas.json).
- Expand GitHub Actions with an optional integration job running live **TimescaleDB + Mosquitto** health/continuous-aggregate verification (`telemetry_5m`).
- Add TimescaleDB `pgvector` SOP/O&M manual RAG retrieval scoped to the `EquipmentDetailScreen` asset inspector.

---

## Contributing & Cross-Agent Workflow

1. **Enable Local Git Hooks Once After Cloning**:
   ```bash
   git config core.hooksPath .githooks
   ```
   - `.githooks/pre-commit`: Blocks direct commits to `main`, files `> 10 MB`, and accidental commits of `data/influx_raw/`, `.venv/`, `node_modules/`, `.env`, or keystores.
   - `.githooks/pre-push`: Verifies `docs/contracts/openapi.json` stays synced with FastAPI (`python docs/contracts/export_openapi.py --check`).
   - Claude Code users also receive automated branch-status injection (`UserPromptSubmit`) and direct-edit blocking on `main` (`PreToolUse`) via [`.claude/settings.json`](.claude/settings.json).
2. **Branch-First & Worktree Best Practices**:
   - Branch off `main` (`git checkout -b feat/your-feature`) or create a worktree (`git worktree add ../AtherBMS-feat -b feat/your-feature`).
   - [`.worktreeinclude`](.worktreeinclude) lists gitignored local essentials (`.env`, `mobile-android/local.properties`, `mobile-android/debug.keystore`) to carry into new worktrees.
   - **Single Shared Docker/BOPTEST Stack**: Keep only one `docker compose` + BOPTEST (`:8001`) + Vite (`:5173`) stack running per machine; run worktree `pytest` specs using isolated SQLite (`backend/tests`) and reuse `.venv` / `node_modules` unless lockfiles changed.
3. **Spec-First & Doc-Sync Before PR**:
   - Read [AGENTS.md](AGENTS.md) (`CLAUDE.md` imports `@AGENTS.md`; `GEMINI.md` stays synchronized) and the scoped `AGENTS.md` for the module you are modifying (`backend/`, `sim-adapter/`, `mobile-android/`, `web-2d-twin/`).
   - For schema, protocol, or control-logic changes, draft a spec from [`docs/specs/_SPEC_TEMPLATE.md`](docs/specs/_SPEC_TEMPLATE.md), update `docs/contracts/` & `docs/adr/`, and update module `AGENTS.md` / `README.md` before finishing.
   - For structural changes, rebase onto `origin/main`, rebuild [graphify-out/GRAPH_REPORT.md](graphify-out/GRAPH_REPORT.md) (or inspect via `npx repomix <module>` using [`repomix.config.json`](repomix.config.json)), verify all tests locally, and open a PR using [`.github/pull_request_template.md`](.github/pull_request_template.md).
