# ADR-0004: Offline Room Outbox for CMMS Only — Zero Delayed Control

- **Status**: Accepted
- **Date**: 2026-12-10
- **Scope**: `mobile-android/`, `backend/`

## Context
Hospital plant mechanics and engineers often inspect mechanical rooms or sub-basements with intermittent Wi-Fi. While work orders, PM checklist logs, and alarm acknowledgments benefit from offline resilience, queueing remote chiller/AHU setpoint overrides offline for delayed execution creates dangerous delayed-actuation hazards once connectivity returns.

## Decision
Use Android Room SQLite (`OfflineDatabase.kt` + `OutboxSyncWorker.kt`) **strictly for read caching (`CachedSnapshotEntity`) and CMMS Field Ops (`PendingTicketEntity`, `PendingPmLogEntity`, `PendingAckEntity`)**:
1. Whenever network state is offline, Offline Queue Mode is enabled, or Sparkplug B status is `STALE`, `RemoteHospitalBmsRepository` and the UI immediately block Priority 8 overrides and relinquishments.
2. Live actuation calls (`writeManualOverrideP8`, `relinquishOverrideP8`) fail fast and never enqueue to Room.

## Consequences
- **Positive**: Field teams keep uninterrupted ticket/PM workflows in mechanical basements without risking stale or unintended equipment actuation hours later.
- **Trade-offs / Constraints**: Equipment setpoint edits require live REST + Sparkplug B `LIVE` state.
- **Verification**: Covered by `mobile-android/app/src/test/java/com/example/RemoteRepositorySafetyTest.kt`.
