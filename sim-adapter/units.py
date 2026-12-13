"""Engineering unit conversions between IBPSA BOPTEST SI units and canonical AetherBMS units."""

from __future__ import annotations

KELVIN_OFFSET = 273.15


def k_to_c(kelvin: float) -> float:
    """Convert Kelvin to Celsius: °C = K - 273.15."""
    return round(float(kelvin) - KELVIN_OFFSET, 4)


def c_to_k(celsius: float) -> float:
    """Convert Celsius to Kelvin: K = °C + 273.15."""
    return round(float(celsius) + KELVIN_OFFSET, 4)


def m3s_to_lps(m3_per_s: float) -> float:
    """Convert volumetric flow m³/s to L/s."""
    return round(float(m3_per_s) * 1000.0, 4)


def w_to_kw(watts: float) -> float:
    """Convert electrical/thermal power Watts to kW."""
    return round(float(watts) / 1000.0, 4)


def frac_to_pct(fraction: float) -> float:
    """Convert 0..1 fraction to 0..100 percent."""
    val = float(fraction)
    return round(val * 100.0 if val <= 1.0 else val, 2)


def pct_to_frac(percent: float) -> float:
    """Convert 0..100 percent to 0..1 fraction."""
    val = float(percent)
    return round(val / 100.0 if val > 1.0 else val, 4)


def normalize_to_canonical(value: float, conversion: str) -> float:
    """Convert raw simulator/Influx value into canonical AetherBMS engineering units."""
    conv = conversion.strip().lower()
    if conv in {"identity", "none", "pa", "c", "degc", "l/s", "kw", "%"}:
        return round(float(value), 4)
    if conv == "k_to_c":
        return k_to_c(value)
    if conv == "m3s_to_lps":
        return m3s_to_lps(value)
    if conv == "w_to_kw":
        return w_to_kw(value)
    if conv == "frac_to_pct":
        return frac_to_pct(value)
    raise ValueError(f"Unsupported canonical normalization rule: {conversion}")


def denormalize_to_si(value: float, conversion: str) -> float:
    """Convert canonical AetherBMS engineering units back into BOPTEST SI units."""
    conv = conversion.strip().lower()
    if conv in {"identity", "none", "pa"}:
        return float(value)
    if conv == "k_to_c":
        return c_to_k(value)
    if conv == "frac_to_pct":
        return pct_to_frac(value)
    if conv == "m3s_to_lps":
        return round(float(value) / 1000.0, 6)
    if conv == "w_to_kw":
        return round(float(value) * 1000.0, 4)
    raise ValueError(f"Unsupported SI denormalization rule: {conversion}")
