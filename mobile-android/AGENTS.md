# `mobile-android/` — Scoped Agent Guide

Read root [AGENTS.md](../AGENTS.md) and `.agents/skills/android-cloud-bridge/SKILL.md` (and `.agents/skills/aetherbms-e2e-testing/SKILL.md` for emulator work) before editing Kotlin, Room, Ktor, or Gradle files.

---

## Package Structure (`app/src/main/java/com/example/`)

- `MainActivity.kt` — Single-activity entry point, RBAC login gate & Compose navigation chrome.
- `domain/model/BmsModels.kt`, `domain/repository/BmsRepository.kt` — Immutable UI/domain state models and repository contract.
- `network/` — `AetherBmsApiService.kt`, `BmsNetworkModels.kt` (`@Serializable` DTOs matching FastAPI), `KtorAetherBmsClient.kt` (HTTP client + `/ws/telemetry` exponential reconnect + connectivity observer).
- `data/remote/` — `RemoteHospitalBmsRepository.kt` and `SnapshotDtoMapper.kt` (live REST + WS sync).
- `data/mock/MockHospitalBmsRepository.kt`, `data/HybridBmsRepository.kt` — Seamless switcher between Live Cloud Server and Mock Demo.
- `local/` — Room SQLite (`OfflineDatabase.kt`, `OfflineSyncModels.kt`, `OutboxSyncWorker.kt`), `BmsPreferencesStore.kt`, and `AuditReportExporter.kt` (CSV + OpenXML `.xlsx` Share/Export).
- `viewmodel/BmsViewModel.kt` — Central `StateFlow` coordinator across floors (`PLANT`, `B2`–`B1`, `GF`, `1F`–`11F`), controls, alarms, Field Ops, and offline safety gates.
- `ui/` — `screens/auth/`, `overview/`, `floorplan/`, `plant/`, `detail/` (`SafeControlDialog`), `alarms/` (`AlarmsAnalyticsCharts` via Vico), `fieldops/`, `settings/`, `components/`, and `theme/`.

---

## Non-Negotiable Rules Here

1. **Offline Equipment Control Is Strictly Prohibited**: Never queue Priority 8 overrides or relinquishments in Room SQLite (`OfflineDatabase.kt`). Only CMMS Field Ops (`PendingTicketEntity`, `PendingPmLogEntity`, `PendingAckEntity`) queue offline. When `OFFLINE` or `STALE`, remote actuation MUST stay locked.
2. **BACnet Priorities 1–6 Read-Only**: UI must display P1–P6 interlocks locked and block writes `< 7`. Manual operator actuation uses Priority 8 with mandatory bounded expiry (`30m`/`1h`/`4h`) and PIN confirmation.
3. **High-Performance HMI Consistency**: Preserve clean surface tones, redundant P1–P4 alarm shape+color+priority indicators, and semantic asset IDs. Never import Python/backend modules or direct BOPTEST URLs here.
4. **Keystore Hygiene**: `debug.keystore` and `.env` remain gitignored. For CI/fresh clones, generate a local debug keystore with `keytool` before APK signing tasks.

---

## Build & Test Commands

```bash
cd mobile-android
./gradlew testDebugUnitTest compileDebugKotlin --no-daemon
./gradlew installDebug --no-daemon
```

## Headless Emulator Provisioning (Agent Reference AVD: `Pixel_8_API_34`)

When setting up the emulator autonomously on a fresh machine (do not ask the user to use Android Studio GUI):
- **SDK Packages (`sdkmanager`)**: `platform-tools`, `emulator`, `platforms;android-36`, `build-tools;36.0.0`, `system-images;android-34;google_apis;x86_64` (use `arm64-v8a` on Apple Silicon).
- **Create AVD**: `echo "no" | avdmanager create avd --force -n Pixel_8_API_34 -k "system-images;android-34;google_apis;x86_64" --device "pixel_8"` (2 GB RAM).
- **Boot in Background**: `Start-Process "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -ArgumentList "-avd","Pixel_8_API_34","-no-snapshot-load"` (Windows) or `nohup emulator -avd Pixel_8_API_34 -no-snapshot-load &` (Linux/macOS), then `adb wait-for-device`.
- **Debug Keystore**: Generate with `keytool` (`alias androiddebugkey`, pass `android`) at `mobile-android/debug.keystore` before `./gradlew installDebug` if absent.
- **Launch App**: `adb shell monkey -p com.aistudio.aetherbms.hxkprv -c android.intent.category.LAUNCHER 1` (target Backend URL: `http://10.0.2.2:8000` or `:8080`).

Unit tests live in `app/src/test/java/com/example/` (`RemoteRepositorySafetyTest`, `KtorApiAndWebSocketTest`, `MultiFloorAndroidTest`, `AuditReportExporterTest`, Robolectric & JUnit tests).
