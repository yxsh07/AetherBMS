"""Tests for multi-floor KMSSH catalog generation, BOPTEST synthesis, and entity-aware replay."""

from __future__ import annotations

from pathlib import Path

from boptest_bridge import BoptestSimulationBridge, PointMappingConfig
from hospital_catalog import HOSPITAL_LEVELS, get_multifloor_zone_specs, synthesize_multifloor_metrics
from influx_replay import NormalizedReplayRow, replay_rows


def test_multifloor_synthesis_covers_all_15_levels_and_ot_panels() -> None:
    base = {
        "ch01.chws_temp": 6.8,
        "ch01.chwr_temp": 12.1,
        "ch01.chw_flow": 18.4,
        "ch01.power_kw": 112.0,
        "ahu01.sup_air_temp": 14.2,
        "AHU01_FAN_CMD": 68.0,
        "CORE_OT.temp": 20.8,
        "CORE_OT.rh": 48.0,
    }
    out = synthesize_multifloor_metrics(base, {"AHU_2F_SAT_SP": 13.5}, tick=3)
    for lvl in HOSPITAL_LEVELS:
        code = lvl["code"]
        assert f"{code}.power_kw" in out
        assert f"{code}.ikw_per_tr" in out
    assert out["ahu_2f.sup_air_temp"] == pytest.approx(13.5, abs=0.2) if False else abs(out["ahu_2f.sup_air_temp"] - 13.5) < 0.2
    assert "ch04.chws_temp" in out
    assert "tank05.level" in out
    assert "OT-02.otpnltemp" in out
    assert len(get_multifloor_zone_specs()) >= 30


def test_bridge_stages_multifloor_priority_8_override() -> None:
    cfg = PointMappingConfig.from_yaml(Path(__file__).resolve().parents[1] / "point_mapping.yaml")
    bridge = BoptestSimulationBridge(mapping=cfg, mode="mock-physics")
    assert bridge.handle_command_message(
        {"point_id": "AHU_4F_SAT_SP", "asset_id": "AHU-4F", "priority_level": 8, "activate": 1, "value": 15.8}
    )
    assert bridge.floor_overrides["AHU_4F_SAT_SP"] == 15.8
    assert bridge.handle_command_message(
        {"point_id": "AHU_4F_SAT_SP", "asset_id": "AHU-4F", "priority_level": 8, "activate": 0, "value": 15.8}
    )
    assert "AHU_4F_SAT_SP" not in bridge.floor_overrides


async def test_entity_aware_influx_point_map_replay(tmp_path: Path) -> None:
    import yaml

    pmap = tmp_path / "map.yaml"
    pmap.write_text(
        yaml.safe_dump(
            {
                "schema_verified": True,
                "mappings": [
                    {
                        "measurement": "components",
                        "entity_id": "kmssh-nas_358",
                        "source_field": "2Fkw",
                        "canonical_point_id": "2F.power_kw",
                        "conversion": "identity",
                    }
                ],
            }
        ),
        encoding="utf-8",
    )
    from datetime import datetime, timezone

    rows = [
        NormalizedReplayRow(
            timestamp=datetime(2026, 7, 12, 0, 0, tzinfo=timezone.utc),
            measurement="components",
            tags={"componentId": "kmssh-nas_358"},
            fields={"2Fkw": 14.5},
        )
    ]
    count = await replay_rows(rows, point_map_path=pmap, sink="none", realtime_sleep=False)
    assert count == 1
