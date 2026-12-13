---
name: android-cloud-bridge
description: Connects the Kotlin + Jetpack Compose Android app in mobile-android/ to the FastAPI backend via Ktor REST/WebSockets, implements Room SQLite offline-first outbox sync for CMMS Field Ops while strictly blocking offline equipment control, and upgrades trend placeholders to Vico native charts while preserving ISA-101 UI styling. Use when wiring Android networking, Room offline persistence, biometric PIN verification, or Vico charts.
---

# Android Cloud Bridge & Offline-First Skill

## Responsibilities

- Maintain strict separation inside `mobile-android/` (`com.example.*` package, single-activity `MainActivity.kt` + Compose `NavHost`): implement the existing `BmsRepository`, `AetherBmsApiService`, `BmsTelemetryWebSocketClient`, and `SyncRepository` contracts without rewriting unrelated Compose screens.
- Preserve **ISA-101 High-Performance HMI** styling (`#12151A` / `#1B2028` neutral dark slate base, no bright green normal fills, no decorative spinning animations, redundant color + shape + priority number alarm badges).
- Wire live REST + WebSocket (`ws://{baseUrl}/ws/telemetry?token={jwt}`) with exponential backoff and Sparkplug B `STALE / OFFLINE` awareness.
- Implement **Room SQLite offline-first persistence** for Field Ops (`tickets`, `pm_logs`, `attendance`, `alarm_acks`) while **strictly prohibiting offline equipment control** (Priority 8 overrides and relinquishes must be blocked whenever offline or `STALE`).
- Replace placeholder trend canvases with native **Vico** (`com.patrykandpatrick.vico:compose-m3`) charts.

## Dependencies

Update `mobile-android/gradle/libs.versions.toml` and `mobile-android/app/build.gradle.kts` (preserving existing AI Studio signing configs and Secrets Gradle plugin):
- **Networking & Serialization**:
  - `io.ktor:ktor-client-okhttp`
  - `io.ktor:ktor-client-websockets`
  - `io.ktor:ktor-client-content-negotiation`
  - `io.ktor:ktor-serialization-kotlinx-json`
  - `org.jetbrains.kotlinx:kotlinx-serialization-json` (already declared)
- **Offline Storage & Settings**:
  - Enable existing `androidx-room-runtime`, `androidx-room-ktx`, `ksp(libs.androidx.room.compiler)`
  - Enable `androidx-datastore-preferences` (for `BackendSettingsConfig` URL + JWT token storage)
- **Charts & Hardware Auth**:
  - `com.patrykandpatrick.vico:compose-m3`
  - `androidx.biometric:biometric`
- **Manifest & Debug Network Security**:
  - `AndroidManifest.xml`: `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA`, `USE_BIOMETRIC`.
  - Debug-only `res/xml/network_security_config.xml` permitting cleartext HTTP/WS for `10.0.2.2` and local LAN testing (`192.168.x.x`), never enabled in release builds.

## Execution Steps

1. **Preserve Mock Mode & Existing Contracts**:
   - Keep `MockHospitalBmsRepository` compiling and selectable via `BackendSettingsConfig.useLiveCloudServer = false`.
   - Match all existing `@Serializable` DTOs in `mobile-android/app/src/main/java/com/example/network/BmsNetworkModels.kt` and `AetherBmsApiService.kt` (`BuildingSnapshotDto`, `PointTrendsResponseDto`, `PointOverrideRequestDto`, `PointRelinquishRequestDto`, `AlarmAckRequestDto`, `CreateTicketRequestDto`, `SubmitPmLogRequestDto`, `TelemetryFrameDto`).

2. **Ktor REST & WebSocket Client (`network/KtorAetherBmsApiService.kt`, `network/KtorTelemetryWebSocketClient.kt`)**:
   - Implement `AetherBmsApiService` using Ktor `HttpClient(OkHttp)` with `Authorization: Bearer <jwt>` header injection and configurable base URL (default `http://10.0.2.2:8000`).
   - Implement `BmsTelemetryWebSocketClient` connecting to `ws://{baseUrl}/ws/telemetry?token={jwt}` with exponential backoff (`1s -> 2s -> 5s -> 15s` max).
   - Flip top-bar/repository freshness to `STALE / OFFLINE` whenever the WebSocket disconnects or a frame reports stale hardware (`NDEATH` / `cur_status == "STALE"`), keeping last-known cached values visible.

3. **Room SQLite Offline-First Outbox (`local/OfflineDatabase.kt`, `local/RoomSyncRepository.kt`, `local/OutboxSyncWorker.kt`)**:
   - Define Room entities and DAOs for:
     - `CachedSnapshotEntity` (last-known `BuildingSnapshotDto` JSON + timestamp)
     - `PendingTicketEntity`
     - `PendingPmLogEntity`
     - `PendingAckEntity`
     - `PendingAttendanceEntity`
   - Persist Field Ops actions (work orders, PM checklists, shift attendance, alarm acks) to Room **first**, then POST; if offline, keep `PENDING` in the outbox and flush automatically via `ConnectivityManager.NetworkCallback` once online.
   - **Control Safety Rule (Critical)**: Remove `POINT_OVERRIDE` from `SyncEntityType` / offline outbox handling in `OfflineSyncModels.kt`. Never queue Priority 8 override or relinquish commands offline—immediately reject/disable remote equipment actuation whenever offline, in `OFFLINE QUEUE` mode, or `STALE`.

4. **Safe Confirmed Control & Live Repository (`data/remote/RemoteHospitalBmsRepository.kt`)**:
   - Implement `BmsRepository` backed by Ktor + Room + `ConnectivityManager`.
   - Enforce the 4-step Confirmed Control Protocol in coordination with `SafeControlDialog.kt`:
     1. Pre-flight check: lock controls with explanatory badge if role is `MECHANIC` or Priority `1–6` / `autoRecipeLocked` is active.
     2. Scoped confirmation: require bounded value, mandatory `RelinquishDuration` (`30m`, `1h`, `4h`), and 4-digit PIN / `BiometricPrompt`.
     3. Closed-loop wait lock: hold `"Command Pending..."` until backend `CommandAckResponseDto` / live telemetry confirms or times out.
     4. Transparent relinquish preview: show exact `fallbackAfterP8` slot & value before calling `POST /api/v1/points/{id}/relinquish`.

5. **Vico Native Trend Charts (`ui/screens/alarms/AlarmsAnalyticsCharts.kt` / `TrendsChartCard.kt`)**:
   - Upgrade trend charts to Vico `CartesianChartHost` + `rememberLineCartesianLayer` plotting live 24h `CHWS` vs. `CHWR` temperatures and `kW/TR` from `GET /api/v1/points/{id}/trends`.
   - Maintain ISA-101 muted contrast, shaded normal operating bands, and 4.5:1 text / 3:1 symbol contrast ratios.

## Verification & Tests

Run `./gradlew testDebugUnitTest compileDebugKotlin` inside `mobile-android/` after any Kotlin or Gradle edit:
- Unit test verifying `RemoteHospitalBmsRepository.writeManualOverrideP8` and `relinquishManualP8` fail immediately when offline or `STALE` and never enqueue `POINT_OVERRIDE` into Room.
- Unit test verifying `RoomSyncRepository` (using Robolectric / in-memory Room DB) persists `WORK_ORDER`, `PM_LOG`, and `ALARM_ACK` offline and flushes them in order upon reconnect.
- Unit test verifying `BmsNetworkJson` deserializes backend `BuildingSnapshotDto`, `TelemetryFrameDto`, and `PointTrendsResponseDto` payloads accurately.
- Unit test verifying WebSocket reconnect backoff progression (`1s -> 2s -> 5s -> 15s`) and `STALE` status transition.
