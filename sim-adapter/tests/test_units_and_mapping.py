"""Tests for SI <-> engineering unit conversions and canonical point_mapping.yaml."""

from __future__ import annotations

from pathlib import Path

import pytest

from boptest_bridge import PointMappingConfig
from units import (
    c_to_k,
    denormalize_to_si,
    frac_to_pct,
    k_to_c,
    m3s_to_lps,
    normalize_to_canonical,
    pct_to_frac,
    w_to_kw,
)


def test_unit_conversions_exact() -> None:
    assert k_to_c(289.65) == pytest.approx(16.5, abs=1e-4)
    assert c_to_k(16.5) == pytest.approx(289.65, abs=1e-4)
    assert m3s_to_lps(0.0184) == pytest.approx(18.4, abs=1e-4)
    assert w_to_kw(112000.0) == pytest.approx(112.0, abs=1e-4)
    assert frac_to_pct(0.68) == pytest.approx(68.0, abs=1e-2)
    assert pct_to_frac(68.0) == pytest.approx(0.68, abs=1e-4)

    assert normalize_to_canonical(279.95, "k_to_c") == pytest.approx(6.8, abs=1e-4)
    assert denormalize_to_si(16.5, "k_to_c") == pytest.approx(289.65, abs=1e-4)
    assert denormalize_to_si(68.0, "frac_to_pct") == pytest.approx(0.68, abs=1e-4)


def test_point_mapping_yaml_loads_all_controls_and_telemetry() -> None:
    cfg = PointMappingConfig.from_yaml(Path(__file__).resolve().parents[1] / "point_mapping.yaml")
    assert cfg.testcase == "multizone_office_simple_air"
    assert cfg.step_seconds == 300
    assert cfg.time_period == "peak_cool_day"
    assert "AHU01_SAT_SP" in cfg.controls_by_point_id
    assert "ahu01.sup_air_sp" in cfg.controls_by_source_tag
    assert any(item["canonical_point_id"] == "ch01.chws_temp" for item in cfg.telemetry)
