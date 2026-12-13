# ADR-0002: BACnet 16-Level Priority Array & Bounded Priority 8 Safety

- **Status**: Accepted
- **Date**: 2026-12-09
- **Scope**: `backend/`, `mobile-android/`, `web-2d-twin/`, `sim-adapter/`

## Context
Hospital HVAC loops (surgical OTs, ICUs, BMT positive isolation, chillers, primary pumps) rely on life-safety, pressure interlocks, and minimum compressor timing guards. Allowing unrestricted remote setpoint overrides from web/mobile apps risks masking safety trips or leaving manual overrides stuck indefinitely.

## Decision
Implement full **BACnet 16-level priority arbitration** in `backend/app/services/priority_array.py`:
1. Priority levels `1–6` are **strictly read-only** across REST, mobile, and web surfaces; any write or relinquish `< 7` MUST fail with `HTTP 403 Forbidden` and write an immutable rejection record in `audit_logs`.
2. Authorized roles (`engineer`, `admin`, `super_admin`; `mechanic` is read-only) issue manual overrides strictly at **Priority 8 (`Manual Operator`)** with a mandatory bounded `expires_at` (`<= 4h`, otherwise `HTTP 422`).
3. FastAPI lifespan runs a periodic background sweeper (`_expiry_sweep_loop`) that auto-relinquishes expired Priority 8 slots (`expires_at <= now()`).
4. Relinquish writes `NULL` (`None`) to the target slot and recomputes `present_value` from the lowest remaining non-`NULL` slot (`1..16`) or falls back to `relinquish_default` (level 17).

## Consequences
- **Positive**: Clear audit accountability, automatic failsafe expiration back to P12 AI Optimizer / P16 Schedule, and strict RBAC enforcement.
- **Trade-offs / Constraints**: Every control endpoint change must preserve HTTP 403/422 guards and immutable `audit_logs` writes.
- **Verification**: Covered by `backend/tests/test_priority_control.py` and `backend/tests/test_auth_rbac.py`.
