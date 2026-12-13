"""Idempotent startup seeder for demo users and the 5-zone Virtual Hospital Brick graph."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from typing import Any

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import hash_secret
from app.db.models import (
    Equipment,
    EquipmentEdge,
    Point,
    Site,
    Space,
    Telemetry,
    User,
    UserRole,
)
from app.db.multifloor_seed import ensure_floors_seeded, seed_multifloor_hospital

PRIORITY_SLOT_NAMES: dict[int, str] = {
    1: "Manual Life Safety",
    2: "Auto Life Safety",
    3: "Available",
    4: "Available",
    5: "Critical Equip Control",
    6: "Min On/Off Lock",
    7: "Available",
    8: "Manual Operator",
    9: "Available",
    10: "Available",
    11: "Available",
    12: "AI Optimizer",
    13: "Demand Limit",
    14: "Available",
    15: "Available",
    16: "Schedule",
}


def build_priority_array(
    p12_value: float | None = None,
    p16_value: float | None = None,
    p6_value: float | None = None,
) -> list[dict[str, Any]]:
    """Construct a standard 16-slot BACnet priority array."""
    slots: list[dict[str, Any]] = []
    for level in range(1, 17):
        val: float | None = None
        note = ""
        if level == 6 and p6_value is not None:
            val = p6_value
            note = "Min On/Off Safety Lock"
        elif level == 12 and p12_value is not None:
            val = p12_value
            note = "AI Plant Optimizer"
        elif level == 16 and p16_value is not None:
            val = p16_value
            note = "Hospital 24x7 Clinical Schedule"
        slots.append(
            {
                "level": level,
                "name": PRIORITY_SLOT_NAMES[level],
                "value": val,
                "source_note": note,
            }
        )
    return slots


def _resolve_initial_slot(slots: list[dict[str, Any]], default_val: float) -> tuple[int, float]:
    for slot in sorted(slots, key=lambda s: int(s["level"])):
        if slot.get("value") is not None:
            return int(slot["level"]), float(slot["value"])
    return 17, float(default_val)


async def seed_database(db: AsyncSession) -> None:
    """Seed demo RBAC users, site, 5 clinical zones, Brick asset graph, points, and baseline telemetry."""
    now = datetime.now(timezone.utc)

    # 1. Demo Users (all 4 RBAC roles)
    existing_users = await db.execute(select(func.count(User.id)))
    if (existing_users.scalar() or 0) == 0:
        demo_pw = hash_secret("demo-pass")
        demo_pin = hash_secret("1234")
        db.add_all(
            [
                User(
                    id="usr-mechanic",
                    email="mechanic@hospital.demo",
                    full_name="Field Mechanic",
                    password_hash=demo_pw,
                    pin_hash=demo_pin,
                    role=UserRole.MECHANIC.value,
                    site_scope="hospital01",
                ),
                User(
                    id="usr-engineer",
                    email="engineer@hospital.demo",
                    full_name="Plant Engineer",
                    password_hash=demo_pw,
                    pin_hash=demo_pin,
                    role=UserRole.ENGINEER.value,
                    site_scope="hospital01",
                ),
                User(
                    id="usr-admin",
                    email="admin@hospital.demo",
                    full_name="Facility Admin",
                    password_hash=demo_pw,
                    pin_hash=demo_pin,
                    role=UserRole.ADMIN.value,
                    site_scope="hospital01",
                ),
                User(
                    id="usr-superadmin",
                    email="superadmin@hospital.demo",
                    full_name="Super Admin",
                    password_hash=demo_pw,
                    pin_hash=demo_pin,
                    role=UserRole.SUPER_ADMIN.value,
                    site_scope="*",
                ),
            ]
        )

    # 2. Site
    site = await db.get(Site, "hospital01")
    if site is None:
        db.add(
            Site(
                id="hospital01",
                name="Virtual Multispecialty Hospital — Floor 1",
                floor_label="Level 1 · Clinical Block",
                timezone_name="Asia/Kolkata",
            )
        )

    await ensure_floors_seeded(db)

    # 3. Five Clinical Spaces (BOPTEST multizone_office_simple_air mapping)
    existing_spaces = await db.execute(select(func.count(Space.id)))
    if (existing_spaces.scalar() or 0) == 0:
        db.add_all(
            [
                Space(
                    id="CORE_OT",
                    site_id="hospital01",
                    boptest_zone_id="BOPTEST-Z1-CORE",
                    code="CORE · OT / ICU",
                    name="Core Surgical OT/ICU",
                    clinical_class="Class A/B OT",
                    ashrae_standard="ASHRAE 170 Operating Room (Pos +15 Pa)",
                    temp_min=19.0,
                    temp_max=22.0,
                    rh_min=40.0,
                    rh_max=55.0,
                    min_ach=20.0,
                    target_pressure_pa=18.0,
                ),
                Space(
                    id="NORTH_ICU",
                    site_id="hospital01",
                    boptest_zone_id="BOPTEST-Z2-NORTH",
                    code="NORTH · General ICU",
                    name="North General ICU",
                    clinical_class="General ICU",
                    ashrae_standard="ASHRAE 170 Intensive Care (6 ACH)",
                    temp_min=21.0,
                    temp_max=24.0,
                    rh_min=40.0,
                    rh_max=60.0,
                    min_ach=6.0,
                    target_pressure_pa=6.0,
                ),
                Space(
                    id="SOUTH_NICU",
                    site_id="hospital01",
                    boptest_zone_id="BOPTEST-Z3-SOUTH",
                    code="SOUTH · NICU",
                    name="South NICU",
                    clinical_class="NICU",
                    ashrae_standard="ASHRAE 170 Neonatal ICU (RH 45–60%)",
                    temp_min=22.0,
                    temp_max=25.0,
                    rh_min=45.0,
                    rh_max=60.0,
                    min_ach=6.0,
                    target_pressure_pa=8.0,
                ),
                Space(
                    id="EAST_BMT",
                    site_id="hospital01",
                    boptest_zone_id="BOPTEST-Z4-EAST",
                    code="EAST · BMT Isolation",
                    name="East BMT Isolation",
                    clinical_class="BMT Positive Isolation",
                    ashrae_standard="ASHRAE 170 Protective Env (12 ACH, +15 Pa)",
                    temp_min=20.0,
                    temp_max=23.0,
                    rh_min=35.0,
                    rh_max=55.0,
                    min_ach=12.0,
                    target_pressure_pa=15.0,
                ),
                Space(
                    id="WEST_OPD",
                    site_id="hospital01",
                    boptest_zone_id="BOPTEST-Z5-WEST",
                    code="WEST · OPD / Ward",
                    name="West OPD/Ward",
                    clinical_class="General Ward",
                    ashrae_standard="NABH General Ward (21–25°C, ≤60% RH)",
                    temp_min=21.0,
                    temp_max=25.0,
                    rh_min=30.0,
                    rh_max=60.0,
                    min_ach=4.0,
                    target_pressure_pa=0.0,
                ),
            ]
        )

    # 4. Equipment (Brick + Haystack semantic graph)
    existing_equip = await db.execute(select(func.count(Equipment.id)))
    if (existing_equip.scalar() or 0) == 0:
        db.add_all(
            [
                Equipment(
                    id="CH-01",
                    site_id="hospital01",
                    space_id=None,
                    name="Air-Cooled Chiller",
                    brick_class="Brick:Chiller",
                    haystack_tags=["equip", "chiller", "air-cooled", "chilled", "water", "primary"],
                    floor_x=10.0,
                    floor_y=20.0,
                    qr_code="QR-CH-01",
                    status="Running",
                    rated_cop=3.30,
                ),
                Equipment(
                    id="CHWP-01",
                    site_id="hospital01",
                    space_id=None,
                    name="Primary CHW Pump",
                    brick_class="Brick:Chilled_Water_Pump",
                    haystack_tags=["equip", "pump", "chilled", "water", "primary", "vfd"],
                    floor_x=25.0,
                    floor_y=20.0,
                    qr_code="QR-CHWP-01",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="HP-01",
                    site_id="hospital01",
                    space_id=None,
                    name="DHW Heat Pump",
                    brick_class="Brick:Heat_Pump",
                    haystack_tags=["equip", "heatPump", "hot", "water"],
                    floor_x=25.0,
                    floor_y=45.0,
                    qr_code="QR-HP-01",
                    status="Running",
                    rated_cop=3.85,
                ),
                Equipment(
                    id="AHU-01",
                    site_id="hospital01",
                    space_id=None,
                    name="Main Clinical AHU",
                    brick_class="Brick:Air_Handling_Unit",
                    haystack_tags=["equip", "ahu", "air", "vav", "clinical"],
                    floor_x=45.0,
                    floor_y=20.0,
                    qr_code="QR-AHU-01",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="VAV-101",
                    site_id="hospital01",
                    space_id="CORE_OT",
                    name="Core OT Terminal Box",
                    brick_class="Brick:VAV",
                    haystack_tags=["equip", "vav", "reheat", "air", "zone"],
                    floor_x=65.0,
                    floor_y=50.0,
                    qr_code="QR-VAV-101",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="VAV-102",
                    site_id="hospital01",
                    space_id="NORTH_ICU",
                    name="North ICU Terminal Box",
                    brick_class="Brick:VAV",
                    haystack_tags=["equip", "vav", "reheat", "air", "zone"],
                    floor_x=65.0,
                    floor_y=15.0,
                    qr_code="QR-VAV-102",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="VAV-103",
                    site_id="hospital01",
                    space_id="SOUTH_NICU",
                    name="South NICU Terminal Box",
                    brick_class="Brick:VAV",
                    haystack_tags=["equip", "vav", "reheat", "air", "zone"],
                    floor_x=65.0,
                    floor_y=85.0,
                    qr_code="QR-VAV-103",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="VAV-104",
                    site_id="hospital01",
                    space_id="EAST_BMT",
                    name="East BMT Isolation Box",
                    brick_class="Brick:VAV",
                    haystack_tags=["equip", "vav", "reheat", "air", "zone"],
                    floor_x=88.0,
                    floor_y=50.0,
                    qr_code="QR-VAV-104",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="VAV-105",
                    site_id="hospital01",
                    space_id="WEST_OPD",
                    name="West OPD/Ward Box",
                    brick_class="Brick:VAV",
                    haystack_tags=["equip", "vav", "air", "zone"],
                    floor_x=42.0,
                    floor_y=50.0,
                    qr_code="QR-VAV-105",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="CORE_OT",
                    site_id="hospital01",
                    space_id="CORE_OT",
                    name="Core Surgical OT/ICU Zone",
                    brick_class="Brick:Zone",
                    haystack_tags=["space", "zone", "clinical", "ot", "icu"],
                    floor_x=65.0,
                    floor_y=50.0,
                    qr_code="QR-ZONE-CORE_OT",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="NORTH_ICU",
                    site_id="hospital01",
                    space_id="NORTH_ICU",
                    name="North General ICU Zone",
                    brick_class="Brick:Zone",
                    haystack_tags=["space", "zone", "clinical", "icu"],
                    floor_x=65.0,
                    floor_y=15.0,
                    qr_code="QR-ZONE-NORTH_ICU",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="SOUTH_NICU",
                    site_id="hospital01",
                    space_id="SOUTH_NICU",
                    name="South NICU Zone",
                    brick_class="Brick:Zone",
                    haystack_tags=["space", "zone", "clinical", "nicu"],
                    floor_x=65.0,
                    floor_y=85.0,
                    qr_code="QR-ZONE-SOUTH_NICU",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="EAST_BMT",
                    site_id="hospital01",
                    space_id="EAST_BMT",
                    name="East BMT Isolation Zone",
                    brick_class="Brick:Zone",
                    haystack_tags=["space", "zone", "clinical", "isolation"],
                    floor_x=88.0,
                    floor_y=50.0,
                    qr_code="QR-ZONE-EAST_BMT",
                    status="Running",
                    rated_cop=1.0,
                ),
                Equipment(
                    id="WEST_OPD",
                    site_id="hospital01",
                    space_id="WEST_OPD",
                    name="West OPD/Ward Zone",
                    brick_class="Brick:Zone",
                    haystack_tags=["space", "zone", "clinical", "opd"],
                    floor_x=42.0,
                    floor_y=50.0,
                    qr_code="QR-ZONE-WEST_OPD",
                    status="Running",
                    rated_cop=1.0,
                ),
            ]
        )

    # 5. Brick Parent-Child Topology Edges: Chiller -> CHWP -> AHU -> VAV -> Zone
    existing_edges = await db.execute(select(func.count(EquipmentEdge.id)))
    if (existing_edges.scalar() or 0) == 0:
        edges = [
            ("CH-01", "CHWP-01", "feeds"),
            ("CHWP-01", "AHU-01", "feeds"),
            ("AHU-01", "VAV-101", "feeds"),
            ("AHU-01", "VAV-102", "feeds"),
            ("AHU-01", "VAV-103", "feeds"),
            ("AHU-01", "VAV-104", "feeds"),
            ("AHU-01", "VAV-105", "feeds"),
            ("VAV-101", "CORE_OT", "feeds"),
            ("VAV-102", "NORTH_ICU", "feeds"),
            ("VAV-103", "SOUTH_NICU", "feeds"),
            ("VAV-104", "EAST_BMT", "feeds"),
            ("VAV-105", "WEST_OPD", "feeds"),
        ]
        db.add_all(
            [
                EquipmentEdge(parent_equip_id=parent_id, child_equip_id=child_id, relation=rel)
                for parent_id, child_id, rel in edges
            ]
        )

    # 6. Points (Writable BACnet Setpoints + Telemetry Sensors)
    existing_points = await db.execute(select(func.count(Point.id)))
    if (existing_points.scalar() or 0) == 0:
        point_specs: list[dict[str, Any]] = [
            # Writable Setpoints (matching MockHospitalBmsRepository IDs)
            dict(
                id="CH01_CHWS_SP",
                equip_id="CH-01",
                label="Leaving Water Setpoint",
                source_tag="ch01.chws_sp",
                unit="°C",
                min_val=6.0,
                max_val=8.0,
                step_val=0.2,
                is_writable=True,
                p12=6.8,
                p16=7.0,
                relinquish_default=7.0,
            ),
            dict(
                id="CHWP01_VFD_CMD",
                equip_id="CHWP-01",
                label="Primary Pump VFD Speed",
                source_tag="chwp01.vfd_cmd",
                unit="%",
                min_val=40.0,
                max_val=100.0,
                step_val=2.0,
                is_writable=True,
                p12=72.0,
                p16=75.0,
                relinquish_default=75.0,
            ),
            dict(
                id="HP01_HW_SP",
                equip_id="HP-01",
                label="DHW Supply Temp Setpoint",
                source_tag="hp01.hw_sp",
                unit="°C",
                min_val=48.0,
                max_val=60.0,
                step_val=0.5,
                is_writable=True,
                p12=None,
                p16=54.5,
                relinquish_default=54.5,
            ),
            dict(
                id="AHU01_SAT_SP",
                equip_id="AHU-01",
                label="Supply Air Temp Setpoint",
                source_tag="ahu01.sup_air_sp",
                unit="°C",
                min_val=12.0,
                max_val=17.5,
                step_val=0.2,
                is_writable=True,
                p12=14.2,
                p16=14.5,
                relinquish_default=14.5,
            ),
            dict(
                id="AHU01_FAN_CMD",
                equip_id="AHU-01",
                label="Supply Fan Speed",
                source_tag="ahu01.fan_spd_cmd",
                unit="%",
                min_val=40.0,
                max_val=100.0,
                step_val=2.0,
                is_writable=True,
                p12=68.0,
                p16=70.0,
                relinquish_default=70.0,
            ),
            dict(
                id="AHU01_CCV_CMD",
                equip_id="AHU-01",
                label="Cooling Coil Valve",
                source_tag="ahu01.ccv_cmd",
                unit="%",
                min_val=15.0,
                max_val=100.0,
                step_val=2.0,
                is_writable=True,
                p12=64.0,
                p16=60.0,
                relinquish_default=60.0,
            ),
            # Read-only Plant & Air Telemetry Sensors
            dict(id="ch01.chws_temp", equip_id="CH-01", label="CHWS Temp", source_tag="chi_reaTSup_y", unit="°C", min_val=0.0, max_val=25.0, val=6.8),
            dict(id="ch01.chwr_temp", equip_id="CH-01", label="CHWR Temp", source_tag="chi_reaTRet_y", unit="°C", min_val=0.0, max_val=30.0, val=12.1),
            dict(id="ch01.chw_flow", equip_id="CH-01", label="CHW Flow", source_tag="chi_reaFloSup_y", unit="L/s", min_val=0.0, max_val=80.0, val=18.4),
            dict(id="ch01.power_kw", equip_id="CH-01", label="Chiller Power", source_tag="chi_reaPChi_y", unit="kW", min_val=0.0, max_val=400.0, val=112.0),
            dict(id="ch01.discharge_temp", equip_id="CH-01", label="Discharge Temp", source_tag="chi_reaTDis_y", unit="°C", min_val=15.0, max_val=70.0, val=38.4),
            dict(id="chwp01.power_kw", equip_id="CHWP-01", label="Pump Power", source_tag="chi_reaPPumDis_y", unit="kW", min_val=0.0, max_val=60.0, val=14.6),
            dict(id="chwp01.dp_kpa", equip_id="CHWP-01", label="Pump Diff Pressure", source_tag="chwp01.dp_kpa", unit="kPa", min_val=0.0, max_val=300.0, val=145.0),
            dict(id="chwp01.runtime_hrs", equip_id="CHWP-01", label="Pump Runtime", source_tag="chwp01.runtime_hrs", unit="hrs", min_val=0.0, max_val=50000.0, val=8.4),
            dict(id="hp01.sup_temp", equip_id="HP-01", label="HP Supply Temp", source_tag="hp01.sup_temp", unit="°C", min_val=20.0, max_val=75.0, val=54.5),
            dict(id="hp01.ret_temp", equip_id="HP-01", label="HP Return Temp", source_tag="hp01.ret_temp", unit="°C", min_val=20.0, max_val=75.0, val=48.2),
            dict(id="hp01.power_kw", equip_id="HP-01", label="HP Power", source_tag="hp01.power_kw", unit="kW", min_val=0.0, max_val=120.0, val=24.8),
            dict(id="hp01.cop", equip_id="HP-01", label="HP COP", source_tag="hp01.cop", unit="COP", min_val=0.0, max_val=8.0, val=3.85),
            dict(id="ahu01.sup_air_temp", equip_id="AHU-01", label="AHU Supply Air Temp", source_tag="hvac_reaAhu_TSup_y", unit="°C", min_val=5.0, max_val=35.0, val=14.2),
            dict(id="ahu01.ret_air_temp", equip_id="AHU-01", label="AHU Return Air Temp", source_tag="hvac_reaAhu_TRet_y", unit="°C", min_val=10.0, max_val=40.0, val=23.4),
            dict(id="ahu01.static_press_pa", equip_id="AHU-01", label="AHU Static Pressure", source_tag="hvac_reaAhu_dp_sup_y", unit="Pa", min_val=0.0, max_val=600.0, val=245.0),
            dict(id="ahu01.fan_power_kw", equip_id="AHU-01", label="AHU Fan Power", source_tag="hvac_reaAhu_PFanSup_y", unit="kW", min_val=0.0, max_val=80.0, val=18.2),
            dict(id="ahu01.oa_damper_pct", equip_id="AHU-01", label="AHU OA Damper", source_tag="ahu01.oa_damper_pct", unit="%", min_val=0.0, max_val=100.0, val=22.0),
            dict(id="ahu01.filter_dp_pa", equip_id="AHU-01", label="AHU Filter Delta-P", source_tag="ahu01.filter_dp_pa", unit="Pa", min_val=0.0, max_val=600.0, val=210.0),
            # Zone Telemetry Sensors (5 clinical zones)
            dict(id="CORE_OT.temp", equip_id="CORE_OT", label="Core OT Temp", source_tag="zone_cor.temp", unit="°C", min_val=10.0, max_val=40.0, val=20.8),
            dict(id="CORE_OT.rh", equip_id="CORE_OT", label="Core OT RH", source_tag="zone_cor.rh", unit="%", min_val=0.0, max_val=100.0, val=48.0),
            dict(id="CORE_OT.cooling_sp", equip_id="CORE_OT", label="Core OT Cooling SP", source_tag="zone_cor.cooling_sp", unit="°C", min_val=16.0, max_val=28.0, val=20.5),
            dict(id="CORE_OT.damper", equip_id="CORE_OT", label="Core OT VAV Damper", source_tag="zone_cor.damper", unit="%", min_val=0.0, max_val=100.0, val=74.0),
            dict(id="CORE_OT.reheat", equip_id="CORE_OT", label="Core OT Reheat Valve", source_tag="zone_cor.reheat", unit="%", min_val=0.0, max_val=100.0, val=12.0),
            dict(id="NORTH_ICU.temp", equip_id="NORTH_ICU", label="North ICU Temp", source_tag="zone_nor.temp", unit="°C", min_val=10.0, max_val=40.0, val=22.4),
            dict(id="NORTH_ICU.rh", equip_id="NORTH_ICU", label="North ICU RH", source_tag="zone_nor.rh", unit="%", min_val=0.0, max_val=100.0, val=51.0),
            dict(id="NORTH_ICU.cooling_sp", equip_id="NORTH_ICU", label="North ICU Cooling SP", source_tag="zone_nor.cooling_sp", unit="°C", min_val=16.0, max_val=28.0, val=22.5),
            dict(id="NORTH_ICU.damper", equip_id="NORTH_ICU", label="North ICU VAV Damper", source_tag="zone_nor.damper", unit="%", min_val=0.0, max_val=100.0, val=62.0),
            dict(id="NORTH_ICU.reheat", equip_id="NORTH_ICU", label="North ICU Reheat Valve", source_tag="zone_nor.reheat", unit="%", min_val=0.0, max_val=100.0, val=8.0),
            dict(id="SOUTH_NICU.temp", equip_id="SOUTH_NICU", label="South NICU Temp", source_tag="zone_sou.temp", unit="°C", min_val=10.0, max_val=40.0, val=23.1),
            dict(id="SOUTH_NICU.rh", equip_id="SOUTH_NICU", label="South NICU RH", source_tag="zone_sou.rh", unit="%", min_val=0.0, max_val=100.0, val=54.0),
            dict(id="SOUTH_NICU.cooling_sp", equip_id="SOUTH_NICU", label="South NICU Cooling SP", source_tag="zone_sou.cooling_sp", unit="°C", min_val=16.0, max_val=28.0, val=23.0),
            dict(id="SOUTH_NICU.damper", equip_id="SOUTH_NICU", label="South NICU VAV Damper", source_tag="zone_sou.damper", unit="%", min_val=0.0, max_val=100.0, val=66.0),
            dict(id="SOUTH_NICU.reheat", equip_id="SOUTH_NICU", label="South NICU Reheat Valve", source_tag="zone_sou.reheat", unit="%", min_val=0.0, max_val=100.0, val=18.0),
            dict(id="EAST_BMT.temp", equip_id="EAST_BMT", label="East BMT Temp", source_tag="zone_eas.temp", unit="°C", min_val=10.0, max_val=40.0, val=21.9),
            dict(id="EAST_BMT.rh", equip_id="EAST_BMT", label="East BMT RH", source_tag="zone_eas.rh", unit="%", min_val=0.0, max_val=100.0, val=46.0),
            dict(id="EAST_BMT.cooling_sp", equip_id="EAST_BMT", label="East BMT Cooling SP", source_tag="zone_eas.cooling_sp", unit="°C", min_val=16.0, max_val=28.0, val=22.0),
            dict(id="EAST_BMT.damper", equip_id="EAST_BMT", label="East BMT VAV Damper", source_tag="zone_eas.damper", unit="%", min_val=0.0, max_val=100.0, val=70.0),
            dict(id="EAST_BMT.reheat", equip_id="EAST_BMT", label="East BMT Reheat Valve", source_tag="zone_eas.reheat", unit="%", min_val=0.0, max_val=100.0, val=10.0),
            dict(id="WEST_OPD.temp", equip_id="WEST_OPD", label="West OPD Temp", source_tag="zone_wes.temp", unit="°C", min_val=10.0, max_val=40.0, val=24.6),
            dict(id="WEST_OPD.rh", equip_id="WEST_OPD", label="West OPD RH", source_tag="zone_wes.rh", unit="%", min_val=0.0, max_val=100.0, val=58.0),
            dict(id="WEST_OPD.cooling_sp", equip_id="WEST_OPD", label="West OPD Cooling SP", source_tag="zone_wes.cooling_sp", unit="°C", min_val=16.0, max_val=28.0, val=24.0),
            dict(id="WEST_OPD.damper", equip_id="WEST_OPD", label="West OPD VAV Damper", source_tag="zone_wes.damper", unit="%", min_val=0.0, max_val=100.0, val=78.0),
            dict(id="WEST_OPD.reheat", equip_id="WEST_OPD", label="West OPD Reheat Valve", source_tag="zone_wes.reheat", unit="%", min_val=0.0, max_val=100.0, val=0.0),
        ]

        points_to_add: list[Point] = []
        for spec in point_specs:
            if spec.get("is_writable"):
                slots = build_priority_array(
                    p12_value=spec.get("p12"),
                    p16_value=spec.get("p16"),
                )
                active_prio, cur_val = _resolve_initial_slot(slots, float(spec["relinquish_default"]))
                reldef = float(spec["relinquish_default"])
            else:
                slots = build_priority_array()
                active_prio = 17
                cur_val = float(spec["val"])
                reldef = cur_val

            points_to_add.append(
                Point(
                    id=spec["id"],
                    equip_id=spec["equip_id"],
                    label=spec["label"],
                    source_tag=spec["source_tag"],
                    unit=spec["unit"],
                    min_val=float(spec["min_val"]),
                    max_val=float(spec["max_val"]),
                    step_val=float(spec.get("step_val", 0.5)),
                    is_writable=bool(spec.get("is_writable", False)),
                    priority_array=slots,
                    relinquish_default=reldef,
                    active_priority=active_prio,
                    cur_val=cur_val,
                    cur_status="LIVE",
                    updated_at=now,
                )
            )
        db.add_all(points_to_add)

    # 7. Baseline 24h Telemetry Samples for Trend Endpoints
    existing_tel = await db.execute(select(func.count(Telemetry.point_id)))
    if (existing_tel.scalar() or 0) == 0:
        tel_rows: list[Telemetry] = []
        base_series = {
            "ch01.chws_temp": [6.7, 6.8, 6.9, 6.8, 6.7, 6.8, 6.9, 6.8, 6.7, 6.8, 6.8, 6.8],
            "ch01.chwr_temp": [11.9, 12.0, 12.2, 12.1, 12.0, 12.1, 12.3, 12.2, 12.0, 12.1, 12.1, 12.1],
            "ch01.power_kw": [108.0, 110.0, 114.0, 112.0, 111.0, 113.0, 115.0, 112.0, 110.0, 112.0, 111.0, 112.0],
            "CH01_CHWS_SP": [6.8] * 12,
            "AHU01_SAT_SP": [14.2] * 12,
        }
        for point_id, values in base_series.items():
            for idx, val in enumerate(values):
                ts = now - timedelta(hours=(len(values) - idx) * 2)
                tel_rows.append(Telemetry(time=ts, point_id=point_id, value=val, quality="ok"))
        db.add_all(tel_rows)

    await seed_multifloor_hospital(db, build_priority_array=build_priority_array, resolve_slot=_resolve_initial_slot)

    await db.commit()
