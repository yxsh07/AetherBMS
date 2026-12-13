"""Lightweight mock-physics simulator emitting SI values like BOPTEST multizone_office_simple_air."""

from __future__ import annotations

import math
from dataclasses import dataclass, field


@dataclass
class MockPhysicsModel:
    """Fallback thermal plant simulator emitting SI measurements (K, m3/s, W, Pa, 0..1)."""

    inject_fault: str = "none"  # none | low-delta-t | nicu-rh
    step_index: int = 0
    overwrites_si: dict[str, float] = field(default_factory=dict)

    def apply_overwrites(self, payload: dict[str, float | int]) -> None:
        """Accept BOPTEST-style <point>_u and <point>_activate pairs."""
        for key, val in list(payload.items()):
            if key.endswith("_activate"):
                base = key[: -len("_activate")]
                u_key = f"{base}_u"
                if int(val) == 1 and u_key in payload:
                    self.overwrites_si[u_key] = float(payload[u_key])
                elif int(val) == 0:
                    self.overwrites_si.pop(u_key, None)

    def advance(self) -> dict[str, float]:
        """Advance one 300-second physics step and return SI measurements matching BOPTEST keys."""
        self.step_index += 1
        wave = math.sin(self.step_index * 0.35)

        chws_k = self.overwrites_si.get("chi_oveTSupSet_u", 279.95)  # 6.8 °C
        if self.inject_fault == "low-delta-t":
            delta_t_k = 2.8 + wave * 0.1  # < 3.5°C Low Delta-T trigger
            flow_m3s = 0.025 + wave * 0.0005  # 25.0 L/s
            eff_kw_per_tr = 1.24
        else:
            delta_t_k = 5.3 + wave * 0.15
            flow_m3s = 0.0184 + wave * 0.0003  # 18.4 L/s
            eff_kw_per_tr = 1.07

        chwr_k = chws_k + delta_t_k
        cooling_kw = flow_m3s * 1000.0 * 4.186 * delta_t_k
        cooling_tr = cooling_kw / 3.517
        chiller_power_w = max(5000.0, cooling_tr * eff_kw_per_tr * 1000.0)
        pump_power_w = 14600.0 * ((flow_m3s / 0.0184) ** 2)

        ahu_tsup_k = self.overwrites_si.get("hvac_oveAhu_TSupSet_u", 287.35)  # 14.2 °C
        ahu_fan_frac = self.overwrites_si.get("hvac_oveAhu_yFan_u", 0.68)
        ahu_dp_pa = self.overwrites_si.get("hvac_oveAhu_dpSet_u", 245.0 * (ahu_fan_frac / 0.68))
        ahu_fan_w = 18200.0 * (ahu_fan_frac / 0.68)

        # Zone temperatures track AHU supply setpoint softly
        sat_offset = (ahu_tsup_k - 287.35) * 0.25
        cor_t_k = self.overwrites_si.get("hvac_oveZonSupCor_TZonCooSet_u", 293.95) + sat_offset + wave * 0.1
        nor_t_k = self.overwrites_si.get("hvac_oveZonSupNor_TZonCooSet_u", 295.55) + sat_offset + wave * 0.1
        sou_t_k = self.overwrites_si.get("hvac_oveZonSupSou_TZonCooSet_u", 296.25) + sat_offset + wave * 0.1
        eas_t_k = self.overwrites_si.get("hvac_oveZonSupEas_TZonCooSet_u", 295.05) + sat_offset + wave * 0.1
        wes_t_k = self.overwrites_si.get("hvac_oveZonSupWes_TZonCooSet_u", 297.75) + sat_offset + wave * 0.1

        sou_rh = 0.64 if self.inject_fault == "nicu-rh" else 0.54

        return {
            "chi_reaTSup_y": round(chws_k, 4),
            "chi_reaTRet_y": round(chwr_k, 4),
            "chi_reaFloSup_y": round(flow_m3s, 6),
            "chi_reaPChi_y": round(chiller_power_w, 2),
            "chi_reaPPumDis_y": round(pump_power_w, 2),
            "hvac_reaAhu_TSup_y": round(ahu_tsup_k + wave * 0.12, 4),
            "hvac_reaAhu_TRet_y": round(296.55 + wave * 0.15, 4),
            "hvac_reaAhu_dp_sup_y": round(ahu_dp_pa, 2),
            "hvac_reaAhu_PFanSup_y": round(ahu_fan_w, 2),
            "hvac_reaZonCor_TZon_y": round(cor_t_k, 4),
            "hvac_reaZonNor_TZon_y": round(nor_t_k, 4),
            "hvac_reaZonSou_TZon_y": round(sou_t_k, 4),
            "hvac_reaZonEas_TZon_y": round(eas_t_k, 4),
            "hvac_reaZonWes_TZon_y": round(wes_t_k, 4),
            "hvac_reaZonCor_RHZon_y": 0.48,
            "hvac_reaZonNor_RHZon_y": 0.51,
            "hvac_reaZonSou_RHZon_y": sou_rh,
            "hvac_reaZonEas_RHZon_y": 0.46,
            "hvac_reaZonWes_RHZon_y": 0.58,
        }

    def get_kpis(self) -> dict[str, float]:
        return {
            "tdis_tot": 0.12,
            "idis_tot": 0.04,
            "ener_tot": 1.85,
            "cost_tot": 0.24,
            "emis_tot": 0.62,
        }
