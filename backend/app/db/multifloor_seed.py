"""Idempotent multi-floor hospital catalog seeder (PLANT, B2, B1, GF, 1F..11F)."""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Any

from sqlalchemy import update
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.models import Equipment, EquipmentEdge, Floor, Point, Space

LEVEL_DEFS: list[tuple[str, int, str, str, float]] = [
    ("PLANT", -3, "Central Chiller & Utility Plant", "plant", 248.0),
    ("B2", -2, "Basement 2 · Plant Vault & Domestic Water", "basement", 34.5),
    ("B1", -1, "Basement 1 · Radiology, Parking & CSSD", "basement", 42.2),
    ("GF", 0, "Ground Floor · Emergency, Triage & OPD Lobby", "emergency", 58.4),
    ("1F", 1, "Floor 1 · Core Surgical OT, ICU & NICU", "clinical_critical", 84.0),
    ("2F", 2, "Floor 2 · Cardiac OT Complex & Cath Lab", "surgical_ot", 76.5),
    ("3F", 3, "Floor 3 · General Surgical Theatres & Recovery", "surgical_ot", 72.8),
    ("4F", 4, "Floor 4 · Oncology, BMT & Transplant Wing", "isolation", 64.2),
    ("5F", 5, "Floor 5 · Orthopedic & Neuro Wards", "inpatient", 51.6),
    ("6F", 6, "Floor 6 · Maternal & Neonatal Inpatient", "inpatient", 48.9),
    ("7F", 7, "Floor 7 · General Medical Ward A", "inpatient", 46.4),
    ("8F", 8, "Floor 8 · General Medical Ward B", "inpatient", 44.8),
    ("9F", 9, "Floor 9 · Executive & Telemetry Suite", "inpatient", 41.2),
    ("10F", 10, "Floor 10 · Dialysis & Diagnostics Lab", "clinical", 53.1),
    ("11F", 11, "Floor 11 · Admin, Medical Education & Roof AHU", "admin", 29.4),
]

OT_CLEANROOMS: list[tuple[str, str, str, str]] = [
    ("OT-01", "1F", "kmssh-nas_26", "1F Core Surgical OT-01 Panel"),
    ("OT-02", "2F", "kmssh-nas_27", "2F Cardiac OT-01 Panel"),
    ("OT-03", "2F", "kmssh-nas_29", "2F Cardiac OT-02 Panel"),
    ("OT-04", "3F", "kmssh-nas_30", "3F Neuro OT-03 Panel"),
    ("OT-05", "3F", "kmssh-nas_31", "3F Ortho OT-04 Panel"),
    ("OT-06", "1F", "kmssh-nas_32", "1F Emergency Trauma OT Panel"),
    ("OT-07", "2F", "kmssh-nas_33", "2F Hybrid Vascular OT Panel"),
    ("OT-08", "3F", "kmssh-nas_250", "3F Transplant Cleanroom OT Panel"),
    ("OT-09", "4F", "kmssh-nas_251", "4F Sterile Procedure Suite Panel"),
]


async def ensure_floors_seeded(db: AsyncSession) -> None:
    """Ensure all 15 hospital levels exist before spaces/equipment are inserted."""
    for code, order, name, ftype, load_kw in LEVEL_DEFS:
        if await db.get(Floor, code) is None:
            db.add(
                Floor(
                    code=code,
                    site_id="hospital01",
                    sort_order=order,
                    name=name,
                    floor_type=ftype,
                    power_kw_point_id=f"{code}.power_kw",
                    ikw_per_tr_point_id=f"{code}.ikw_per_tr",
                    design_load_kw=load_kw,
                )
            )
    await db.flush()


async def seed_multifloor_hospital(db: AsyncSession, *, build_priority_array, resolve_slot) -> None:
    """Upgrade/seed all 15 hospital levels, full plant train, OT suites, AHUs, zones, and submeters."""
    now = datetime.now(timezone.utc)
    await ensure_floors_seeded(db)

    # If Floor B2 AHUs already exist, upgrade is already complete
    if await db.get(Equipment, "AHU-B2") is not None:
        return

    # 2. Tag existing Central Plant core equipment onto PLANT floor while keeping backward compat
    for central_id in ("CH-01", "CHWP-01", "HP-01"):
        await db.execute(
            update(Equipment)
            .where(Equipment.id == central_id)
            .values(floor_code="PLANT", subsystem="central_plant")
        )
    for pid in (
        "ch01.chws_temp", "ch01.chwr_temp", "ch01.chw_flow", "ch01.power_kw", "ch01.discharge_temp", "CH01_CHWS_SP",
        "CHWP01_VFD_CMD", "chwp01.dp_kpa", "chwp01.power_kw", "chwp01.runtime_hrs",
        "HP01_HW_SP", "hp01.sup_temp", "hp01.ret_temp", "hp01.power_kw", "hp01.cop",
    ):
        await db.execute(update(Point).where(Point.id == pid).values(floor_code="PLANT"))

    async def add_equip(
        eid: str,
        floor_code: str,
        name: str,
        brick_class: str,
        subsystem: str,
        tags: list[str],
        space_id: str | None = None,
        metadata: dict[str, Any] | None = None,
    ) -> None:
        if await db.get(Equipment, eid) is None:
            db.add(
                Equipment(
                    id=eid,
                    site_id="hospital01",
                    floor_code=floor_code,
                    space_id=space_id,
                    name=name,
                    brick_class=brick_class,
                    subsystem=subsystem,
                    haystack_tags=tags,
                    metadata_json=metadata or {},
                    floor_x=0.5,
                    floor_y=0.5,
                    qr_code=f"AETHER:{eid}",
                    status="Running",
                    rated_cop=3.35,
                )
            )

    async def add_point(
        pid: str,
        equip_id: str,
        floor_code: str,
        label: str,
        source_tag: str,
        unit: str,
        default_val: float,
        *,
        category: str = "telemetry",
        writable: bool = False,
        min_val: float = 0.0,
        max_val: float = 100.0,
        step_val: float = 0.5,
    ) -> None:
        if await db.get(Point, pid) is None:
            slots = build_priority_array(p12_value=default_val if writable else None)
            active_p, val = resolve_slot(slots, default_val)
            db.add(
                Point(
                    id=pid,
                    equip_id=equip_id,
                    floor_code=floor_code,
                    category=category,
                    label=label,
                    source_tag=source_tag,
                    unit=unit,
                    min_val=min_val,
                    max_val=max_val,
                    step_val=step_val,
                    is_writable=writable,
                    priority_array=slots,
                    relinquish_default=default_val,
                    active_priority=active_p,
                    cur_val=val,
                    cur_status="LIVE",
                    updated_at=now,
                )
            )

    async def add_edge(parent_id: str, child_id: str, relation: str = "feeds") -> None:
        db.add(EquipmentEdge(parent_equip_id=parent_id, child_equip_id=child_id, relation=relation))

    # 3. Remaining Central Plant Units (CH-02..04, CHWP-02..05, CDP-01..04, CT-01..04, TANK-01..05)
    for ch_idx, kmssh_id in [(2, "kmssh-nas_223"), (3, "kmssh-nas_224"), (4, "kmssh-nas_237")]:
        cid = f"CH-0{ch_idx}"
        p = f"ch0{ch_idx}"
        await add_equip(cid, "PLANT", f"Water-Cooled Chiller 0{ch_idx}", "brick:Chiller", "central_plant", ["chiller", "waterCooled"], metadata={"kmssh_id": kmssh_id})
        await add_point(f"{p}.chws_temp", cid, "PLANT", "CHWS Supply Temp", f"{kmssh_id}.coollwt", "°C", 6.9 + (ch_idx - 2) * 0.15)
        await add_point(f"{p}.chwr_temp", cid, "PLANT", "CHWR Return Temp", f"{kmssh_id}.coolewt", "°C", 12.1)
        await add_point(f"{p}.chw_flow", cid, "PLANT", "CHW Evaporator Flow", f"{kmssh_id}.chlwaterflow", "L/s", 17.2)
        await add_point(f"{p}.power_kw", cid, "PLANT", "Chiller Power", f"{kmssh_id}.kw", "kW", 96.0)
        await add_point(f"{p}.cond_ewt", cid, "PLANT", "Condenser EWT", f"{kmssh_id}.condewt", "°C", 24.8)
        await add_point(f"{p}.cond_lwt", cid, "PLANT", "Condenser LWT", f"{kmssh_id}.condlwt", "°C", 29.4)
        await add_point(f"{p}.cond_approach", cid, "PLANT", "Condenser Approach", f"{kmssh_id}.condapproach", "°C", 1.9)
        await add_point(f"CH0{ch_idx}_CHWS_SP", cid, "PLANT", f"CH-0{ch_idx} CHWS Setpoint", f"{kmssh_id}.setpoint", "°C", 6.8, category="setpoint", writable=True, min_val=5.0, max_val=12.0, step_val=0.2)

    for p_idx in range(2, 6):
        pid = f"CHWP-0{p_idx}"
        kmssh_id = f"kmssh-nas_{224 + p_idx}"
        await add_equip(pid, "PLANT", f"Primary CHW Pump 0{p_idx}", "brick:Chilled_Water_Pump", "central_plant", ["pump", "primary"], metadata={"kmssh_id": kmssh_id})
        await add_point(f"CHWP0{p_idx}_VFD_CMD", pid, "PLANT", "VFD Speed Command", f"{kmssh_id}.outputfrequency", "%", 68.0, category="command", writable=True, min_val=30.0, max_val=100.0, step_val=1.0)
        await add_point(f"chwp0{p_idx}.dp_kpa", pid, "PLANT", "Differential Pressure", f"{kmssh_id}.head", "kPa", 145.0)
        await add_point(f"chwp0{p_idx}.power_kw", pid, "PLANT", "Pump Power", f"{kmssh_id}.kw", "kW", 13.8)
        await add_edge(f"CH-0{min(p_idx, 4)}", pid)

    for c_idx, kmssh_id in [(1, "kmssh-nas_230"), (2, "kmssh-nas_231"), (3, "kmssh-nas_232"), (4, "kmssh-nas_238")]:
        cid = f"CDP-0{c_idx}"
        await add_equip(cid, "PLANT", f"Condenser Water Pump 0{c_idx}", "brick:Condenser_Water_Pump", "central_plant", ["pump", "condenser"], metadata={"kmssh_id": kmssh_id})
        await add_point(f"cdp0{c_idx}.waterflow", cid, "PLANT", "Condenser Flow", f"{kmssh_id}.waterflow", "L/s", 25.0)
        await add_point(f"cdp0{c_idx}.power_kw", cid, "PLANT", "Condenser Pump Power", f"{kmssh_id}.kw", "kW", 17.0)
        await add_edge(f"CH-0{c_idx}", cid, "condenses")

        ctid = f"CT-0{c_idx}"
        ct_kmssh = f"kmssh-nas_{232 + c_idx}"
        await add_equip(ctid, "PLANT", f"Cooling Tower Cell 0{c_idx}", "brick:Cooling_Tower", "central_plant", ["coolingTower"], metadata={"kmssh_id": ct_kmssh})
        await add_point(f"ct0{c_idx}.approach", ctid, "PLANT", "Tower Approach", f"{ct_kmssh}.approach", "°C", 2.2)
        await add_point(f"ct0{c_idx}.wetbulb", ctid, "PLANT", "Ambient Wet Bulb", f"{ct_kmssh}.wetbulb", "°C", 22.5)
        await add_edge(cid, ctid, "feeds")

    for t_idx, kmssh_id in [(1, "kmssh-nas_671"), (2, "kmssh-nas_672"), (3, "kmssh-nas_673"), (4, "kmssh-nas_674"), (5, "kmssh-nas_686")]:
        tid = f"TANK-0{t_idx}"
        await add_equip(tid, "B2", f"Hospital Water Tank 0{t_idx}", "brick:Water_Tank", "utilities", ["tank", "water"], metadata={"kmssh_id": kmssh_id})
        await add_point(f"tank0{t_idx}.level", tid, "B2", "Tank Level", f"{kmssh_id}.level", "%", 70.5)

    # 4. Floor Spaces, Floor AHUs, Submeters & IAQ Sensors for every floor
    from dataclasses import dataclass

    # Inline canonical multi-floor zone specs synced with sim-adapter/hospital_catalog.py
    extra_zones: list[tuple[str, str, str, str, str, str, float, float, float, float, float]] = [
        ("PLANT_CHILLER_HALL", "PLANT", "cor", "Chiller & Pump Hall", "Plant Utility", "ASHRAE 15 Plant Room", 18.0, 30.0, 25.0, 75.0, -2.0),
        ("PLANT_TOWER_DECK", "PLANT", "eas", "Condenser & Tank Manifold Deck", "Plant Utility", "ASHRAE 15 Cooling Yard", 18.0, 32.0, 25.0, 80.0, 0.0),
        ("B2_TANK_VAULT", "B2", "cor", "B2 Domestic & CHW Tank Vault", "Basement Utility", "ASHRAE Basement", 20.0, 28.0, 30.0, 75.0, -5.0),
        ("B2_LT_PANEL", "B2", "wes", "B2 Main LT Electrical Vault", "Electrical Vault", "NFPA 70 Electrical Room", 18.0, 26.0, 30.0, 65.0, -2.0),
        ("B1_CSSD_STERILE", "B1", "nor", "B1 CSSD Sterile Storage", "Sterile Supply", "ASHRAE 170 CSSD", 18.0, 23.0, 30.0, 60.0, 12.0),
        ("B1_RADIOLOGY_MRI", "B1", "cor", "B1 MRI & CT Scan Bay", "Radiology", "OEM MRI Spec", 19.0, 22.0, 40.0, 60.0, 5.0),
        ("GF_EMERGENCY_ER", "GF", "nor", "GF Emergency & Trauma Triage", "Emergency Dept", "ASHRAE 170 ED", 20.0, 24.0, 30.0, 60.0, 2.5),
        ("GF_PHARMACY_OPD", "GF", "wes", "GF Central OPD & Pharmacy", "OPD Lobby", "ASHRAE 170 OPD", 21.0, 25.0, 30.0, 60.0, 0.0),
        ("2F_CARDIAC_OT1", "2F", "cor", "2F Cardiac OT-01 Suite", "Class A OT", "ASHRAE 170 OT (+22 Pa)", 18.0, 22.0, 30.0, 60.0, 22.0),
        ("2F_CARDIAC_OT2", "2F", "nor", "2F Cardiac OT-02 Suite", "Class A OT", "ASHRAE 170 OT (+22 Pa)", 18.0, 22.0, 30.0, 60.0, 22.0),
        ("2F_CATH_LAB", "2F", "eas", "2F Hybrid Cath Lab", "Procedure Room", "ASHRAE 170 (+15 Pa)", 19.0, 23.0, 30.0, 60.0, 15.0),
        ("3F_NEURO_OT3", "3F", "cor", "3F Neuro OT-03 Suite", "Class A OT", "ASHRAE 170 OT (+20 Pa)", 18.0, 22.0, 30.0, 60.0, 20.0),
        ("3F_ORTHO_OT4", "3F", "nor", "3F Ortho OT-04 Suite", "Class A OT", "ASHRAE 170 OT (+20 Pa)", 18.0, 22.0, 30.0, 60.0, 20.0),
        ("3F_PACU_RECOVERY", "3F", "sou", "3F PACU Post-Op Recovery", "PACU", "ASHRAE 170 PACU", 21.0, 24.0, 30.0, 60.0, 2.5),
        ("4F_BMT_ISO_1", "4F", "eas", "4F BMT Positive Isolation North", "Protective Iso", "ASHRAE 170 PE (+18 Pa)", 20.0, 24.0, 30.0, 60.0, 18.0),
        ("4F_ONCO_WARD", "4F", "wes", "4F Oncology Day Care", "Inpatient Ward", "ASHRAE 170 Ward", 21.0, 25.0, 30.0, 60.0, 0.0),
    ]
    for fnum in range(5, 12):
        code = f"{fnum}F"
        lvl_name = next(l[2] for l in LEVEL_DEFS if l[0] == code).split("·", 1)[-1].strip()
        extra_zones.append((f"{code}_WING_A", code, "nor", f"{code} {lvl_name} East", "Clinical Wing", "ASHRAE 170 Ward", 21.0, 25.0, 30.0, 60.0, 0.0))
        extra_zones.append((f"{code}_WING_B", code, "wes", f"{code} {lvl_name} West", "Clinical Wing", "ASHRAE 170 Ward", 21.0, 25.0, 30.0, 60.0, 0.0))

    # Create Floor AHU + Energy Submeter for every level, linked to CHWP & Zones
    floor_ahu_by_code: dict[str, str] = {"1F": "AHU-01"}
    for code, _order, lvl_name, _ftype, load_kw in LEVEL_DEFS:
        meter_id = f"MTR-{code}"
        await add_equip(meter_id, code, f"{code} Floor Energy & Plant KPI Meter", "brick:Electrical_Meter", "energy", ["meter", "power", code.lower()])
        await add_point(f"{code}.power_kw", meter_id, code, f"{code} Power Demand", f"kmssh.rollup.{code}.kw", "kW", load_kw)
        await add_point(f"{code}.ikw_per_tr", meter_id, code, f"{code} Plant Efficiency", f"kmssh.rollup.{code}.ikwtr", "kW/TR", 0.91)
        if code != "PLANT":
            await add_point(f"{code}.co2_ppm", meter_id, code, f"{code} IAQ CO2", f"kmssh.iaq.{code}.co2", "ppm", 440.0)

        if code not in {"PLANT", "1F"}:
            ahu_id = f"AHU-{code}"
            floor_ahu_by_code[code] = ahu_id
            low = f"ahu_{code.lower()}"
            await add_equip(ahu_id, code, f"{code} Floor Main AHU", "brick:Air_Handling_Unit", "airside", ["ahu", code.lower()])
            await add_point(f"AHU_{code}_SAT_SP", ahu_id, code, f"{code} Supply Air Setpoint", f"{low}.sat_sp", "°C", 14.2, category="setpoint", writable=True, min_val=11.0, max_val=20.0, step_val=0.5)
            await add_point(f"AHU_{code}_FAN_CMD", ahu_id, code, f"{code} Supply Fan VFD", f"{low}.fan_cmd", "%", 68.0, category="command", writable=True, min_val=25.0, max_val=100.0, step_val=1.0)
            await add_point(f"{low}.sup_air_temp", ahu_id, code, "Supply Air Temp", f"{low}.sup_air_temp", "°C", 14.2)
            await add_point(f"{low}.ret_air_temp", ahu_id, code, "Return Air Temp", f"{low}.ret_air_temp", "°C", 23.2)
            await add_point(f"{low}.fan_speed", ahu_id, code, "Fan Speed", f"{low}.fan_speed", "%", 68.0)
            await add_point(f"{low}.static_press_pa", ahu_id, code, "Static Pressure", f"{low}.static_press_pa", "Pa", 240.0)
            await add_edge("CHWP-01", ahu_id, "feeds")

    # Seed OT Cleanroom AHUs (kmssh-nas_26..251)
    for idx, (ot_id, fcode, kmssh_id, ot_name) in enumerate(OT_CLEANROOMS, 1):
        await add_equip(ot_id, fcode, ot_name, "brick:Operating_Room_AHU", "clinical_ot", ["ahu", "ot", "hepa"], metadata={"kmssh_id": kmssh_id})
        await add_point(f"{ot_id}.otpnltemp", ot_id, fcode, "Surgeon Panel Temp", f"{kmssh_id}.otpnltemp", "°C", 20.2)
        await add_point(f"{ot_id}.otsettemp", ot_id, fcode, "OT Setpoint Temp", f"{kmssh_id}.otsettemp", "°C", 20.0)
        await add_point(f"{ot_id}.dp1", ot_id, fcode, "Cleanroom Positive DP", f"{kmssh_id}.dp1", "Pa", 20.5)
        await add_point(f"{ot_id}.rh", ot_id, fcode, "Cleanroom RH", f"{kmssh_id}.ahum", "%", 48.0)
        await add_point(f"{ot_id.replace('-', '')}_SETPOINT", ot_id, fcode, f"{ot_id} Panel Setpoint", f"{kmssh_id}.otsettemp_sp", "°C", 20.0, category="setpoint", writable=True, min_val=17.0, max_val=24.0, step_val=0.5)
        await add_edge(floor_ahu_by_code.get(fcode, "CHWP-01"), ot_id, "feeds")

    # Seed Multi-Floor Spaces & Space Sensor Points + Parent Edges
    for zid, fcode, bop_id, name, cclass, ashrae, tmin, tmax, rmin, rmax, press in extra_zones:
        if await db.get(Space, zid) is None:
            db.add(
                Space(
                    id=zid,
                    site_id="hospital01",
                    floor_code=fcode,
                    boptest_zone_id=bop_id,
                    code=zid.replace("_", " · "),
                    name=name,
                    clinical_class=cclass,
                    ashrae_standard=ashrae,
                    temp_min=tmin,
                    temp_max=tmax,
                    rh_min=rmin,
                    rh_max=rmax,
                    min_ach=20.0 if "OT" in cclass else 6.0,
                    target_pressure_pa=press,
                )
            )
        await add_equip(zid, fcode, f"{name} Terminal VAV", "brick:VAV", "terminal", ["vav", "zone", fcode.lower()], space_id=zid)
        mid_t = round((tmin + tmax) / 2.0, 2)
        mid_rh = round((rmin + rmax) / 2.0, 1)
        await add_point(f"{zid}.temp", zid, fcode, "Zone Air Temp", f"zone.{zid.lower()}.temp", "°C", mid_t)
        await add_point(f"{zid}.rh", zid, fcode, "Zone Relative Humidity", f"zone.{zid.lower()}.rh", "%", mid_rh)
        await add_point(f"{zid}.cooling_sp", zid, fcode, "Zone Cooling Setpoint", f"zone.{zid.lower()}.sp", "°C", mid_t, category="setpoint", writable=True, min_val=17.0, max_val=27.0, step_val=0.5)
        await add_point(f"{zid}.damper", zid, fcode, "VAV Damper Pos", f"zone.{zid.lower()}.damper", "%", 60.0)
        parent_id = floor_ahu_by_code.get(fcode, "CH-01")
        await add_edge(parent_id, zid, "feeds")
