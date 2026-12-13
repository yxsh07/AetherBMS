# KMSSH-NAS Full Hospital Asset & Sensor Catalog (`B2–B1`, `GF`, `1F–11F` & Central Plant)

Generated from raw Flux CSV inspection of `data/influx_raw/kmssh-nas_raw_influx_2026-07-12_to_2026-07-14/`.

- **Total Verified `components` Entities**: **571**
- **Total Verified `device` Entities**: **1949**
- **Schema-Verified Central Plant**: 4 Chillers, 5 Primary Pumps, 4 Condenser Pumps, 4 Cooling Towers, 5 Water Tanks
- **Schema-Verified Airside Clinical**: 9 OT Cleanroom AHUs (`otpnltemp`/`otsettemp`), 53 Standard AHUs/FAHUs, 121 VAV/FCUs
- **Multi-Floor Rollup Meters (`kmssh-nas_358, kmssh-nas_486, kmssh-nas_500, kmssh-nas_631`)**: Explicit floor energy/efficiency series for `B2`, `B1`, `GF`, and `1F`–`11F`

## 1. Central Plant & Utility Assets (Schema-Verified)
- **Chillers (4)**: `kmssh-nas_222`, `kmssh-nas_223`, `kmssh-nas_224`, `kmssh-nas_237`
- **Primary CHW Pumps (5)**: `kmssh-nas_225`, `kmssh-nas_226`, `kmssh-nas_227`, `kmssh-nas_228`, `kmssh-nas_229`
- **Condenser Water Pumps (4)**: `kmssh-nas_230`, `kmssh-nas_231`, `kmssh-nas_232`, `kmssh-nas_238`
- **Cooling Towers (4)**: `kmssh-nas_233`, `kmssh-nas_234`, `kmssh-nas_235`, `kmssh-nas_236`
- **Water Tanks (5)**: `kmssh-nas_671`, `kmssh-nas_672`, `kmssh-nas_673`, `kmssh-nas_674`, `kmssh-nas_686`

## 2. Multi-Floor Slot Allocation (`B2–B1`, `GF`, `1F–11F`)
> Note: Individual `kmssh-nas_<N>` AHU/FCU IDs lack a floor column in raw Influx exports; slots below map them deterministically for BMS floor navigation and can be adjusted in `sim-adapter/influx_point_map.yaml` before historical replay.

| Level | Description | Floor Power & iKW/TR Telemetry | Mapped AHUs / OT Units | Mapped VAV/FCUs |
|---|---|---|---|---|
| **PLANT** | Central Chiller & Utility Plant | `ch01..04.power_kw`, `PLANT.ikw_per_tr` | Chillers/Pumps/Towers | Plant / Direct |
| **B2** | Basement 2 · Plant Vault & Domestic Water | `b2kw`, `b2ikW/TR` | kmssh-nas_10 (AHU/FAHU), kmssh-nas_121 (AHU/FAHU), kmssh-nas_248 (AHU/FAHU), kmssh-nas_540 (AHU/FAHU) | 9 units |
| **B1** | Basement 1 · Radiology, Parking & CSSD | `b1kw`, `b1ikW/TR` | kmssh-nas_100 (AHU/FAHU), kmssh-nas_123 (AHU/FAHU), kmssh-nas_249 (AHU/FAHU), kmssh-nas_568 (AHU/FAHU) | 9 units |
| **GF** | Ground Floor · Emergency, Triage & OPD Lobby | `gfkw`, `gfikW/TR` | kmssh-nas_101 (AHU/FAHU), kmssh-nas_124 (AHU/FAHU), kmssh-nas_252 (AHU/FAHU), kmssh-nas_569 (AHU/FAHU) | 9 units |
| **1F** | Floor 1 · Core Surgical OT, ICU & NICU | `1fkw`, `1fikW/TR` | kmssh-nas_250 (OT Cleanroom AHU), kmssh-nas_251 (OT Cleanroom AHU), kmssh-nas_103 (AHU/FAHU), kmssh-nas_125 (AHU/FAHU) (+2) | 9 units |
| **2F** | Floor 2 · Cardiac OT Complex & Cath Lab | `2fkw`, `2fikW/TR` | kmssh-nas_26 (OT Cleanroom AHU), kmssh-nas_27 (OT Cleanroom AHU), kmssh-nas_29 (OT Cleanroom AHU), kmssh-nas_104 (AHU/FAHU) (+3) | 9 units |
| **3F** | Floor 3 · General Surgical Theatres & Recovery | `3fkw`, `3fikW/TR` | kmssh-nas_30 (OT Cleanroom AHU), kmssh-nas_31 (OT Cleanroom AHU), kmssh-nas_32 (OT Cleanroom AHU), kmssh-nas_105 (AHU/FAHU) (+3) | 9 units |
| **4F** | Floor 4 · Oncology, BMT & Transplant Wing | `4fkw`, `4fikW/TR` | kmssh-nas_33 (OT Cleanroom AHU), kmssh-nas_106 (AHU/FAHU), kmssh-nas_128 (AHU/FAHU), kmssh-nas_451 (AHU/FAHU) (+1) | 9 units |
| **5F** | Floor 5 · Orthopedic & Neuro Wards | `5fkw`, `5fikW/TR` | kmssh-nas_108 (AHU/FAHU), kmssh-nas_134 (AHU/FAHU), kmssh-nas_452 (AHU/FAHU), kmssh-nas_96 (AHU/FAHU) | 9 units |
| **6F** | Floor 6 · Maternal & Neonatal Inpatient | `6fkw`, `6fikW/TR` | kmssh-nas_110 (AHU/FAHU), kmssh-nas_135 (AHU/FAHU), kmssh-nas_458 (AHU/FAHU), kmssh-nas_97 (AHU/FAHU) | 9 units |
| **7F** | Floor 7 · General Medical Ward A | `7fkw`, `7fikW/TR` | kmssh-nas_115 (AHU/FAHU), kmssh-nas_136 (AHU/FAHU), kmssh-nas_527 (AHU/FAHU), kmssh-nas_98 (AHU/FAHU) | 8 units |
| **8F** | Floor 8 · General Medical Ward B | `8fkw`, `8fikW/TR` | kmssh-nas_117 (AHU/FAHU), kmssh-nas_138 (AHU/FAHU), kmssh-nas_528 (AHU/FAHU), kmssh-nas_99 (AHU/FAHU) | 8 units |
| **9F** | Floor 9 · Executive & Telemetry Suite | `9fkw`, `9fikW/TR` | kmssh-nas_118 (AHU/FAHU), kmssh-nas_18 (AHU/FAHU), kmssh-nas_537 (AHU/FAHU) | 8 units |
| **10F** | Floor 10 · Dialysis & Diagnostics Lab | `10fkw`, `10fikW/TR` | kmssh-nas_119 (AHU/FAHU), kmssh-nas_19 (AHU/FAHU), kmssh-nas_538 (AHU/FAHU) | 8 units |
| **11F** | Floor 11 · Admin, Medical Education & Roof AHU | `11fkw`, `11fikW/TR` | kmssh-nas_120 (AHU/FAHU), kmssh-nas_247 (AHU/FAHU), kmssh-nas_539 (AHU/FAHU) | 8 units |