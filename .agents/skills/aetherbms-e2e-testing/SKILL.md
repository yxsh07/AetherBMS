---
name: aetherbms-e2e-testing
description: Runs full-stack end-to-end debugging, rebuilds, and verification across the AetherBMS Docker FastAPI/TimescaleDB/Mosquitto backend, sim-adapter, and Android APK running on an Android Emulator via ADB and ARTEMIS MCP. Use when launching the emulator, installing APKs, diagnosing HTTP/WebSocket or crash logs, or modifying and re-testing both Android and backend code in lockstep.
---

# AetherBMS End-to-End Debug & Test Skill

## Responsibilities

- Enforce module isolation per [GEMINI.md](file:///d:/AtherBMS/GEMINI.md): keep changes scoped cleanly to `mobile-android/`, `backend/`, or `sim-adapter/`.
- Orchestrate full-stack verification cleanly:
  1. Backend + DB + MQTT (`docker compose up -d --build` + `pytest` inside `backend/`).
  2. Simulation physics (`sim-adapter/` BOPTEST or `--mode mock-physics`).
  3. Android APK (`gradle assembleDebug` + `testDebugUnitTest` + `adb install -r`).
  4. Live device/emulator UI testing via **ARTEMIS MCP** (`mobile_diagnose`, `mobile_run_task`, `mobile_get_device_state`, `mobile_inspect_trace`) and `adb logcat`.

## Emulator & Environment Setup

- SDK Root: `C:\Users\ASUS\AppData\Local\Android\Sdk` (`ANDROID_HOME` / `mobile-android/local.properties`).
- **Never run foreground `emulator -avd` directly** in a shell tool call (it blocks). Always launch via ARTEMIS:
  ```text
  mobile_diagnose(launch_avd="<avd_name>")
  ```
  Wait ~60s and re-run `mobile_diagnose()` until `emulator.status == "ready"` and `device` is populated.
- If port `8000` is held by `aetherbms-backend`, ARTEMIS runs in standalone mode (or configure `ARTEMIS_DAEMON_PORT=8005` in `C:\Users\ASUS\artemis\.env`).

## Step-by-Step Build, Deploy & Debug Workflow

### 1. Start & Verify Server Stack
```powershell
docker compose up -d --build
curl.exe -s http://localhost:8000/health
d:\AtherBMS\backend\.venv\Scripts\python.exe -m pytest d:\AtherBMS\backend\tests -v
```
- Confirm `mqtt_connected: true` and TimescaleDB healthy.

### 2. Optional Telemetry Feed (`sim-adapter/`)
- Start mock or BOPTEST simulation feeding MQTT/TimescaleDB:
  ```powershell
  d:\AtherBMS\sim-adapter\.venv\Scripts\python.exe d:\AtherBMS\sim-adapter\boptest_bridge.py --mode mock-physics
  ```

### 3. Build, Unit Test & Install Android APK
```powershell
Set-Location "d:\AtherBMS\mobile-android"
$env:ANDROID_HOME = "C:\Users\ASUS\AppData\Local\Android\Sdk"
& "C:\Users\ASUS\.gradle\wrapper\dists\gradle-9.3.1-bin\23ovyewtku6u96viwx3xl3oks\gradle-9.3.1\bin\gradle.bat" compileDebugKotlin testDebugUnitTest assembleDebug --no-daemon
adb install -r d:\AtherBMS\mobile-android\app\build\outputs\apk\debug\app-debug.apk
```
- Package / launchable activity ID (`applicationId` from `app/build.gradle.kts`): `com.aistudio.aetherbms.hxkprv` (Kotlin namespace `com.example`, launch activity `com.example.MainActivity`).

### 4. Debug & Inspect Live Logs
- **Android crashes / Ktor HTTP / WebSocket / Room**:
  ```powershell
  adb logcat -c
  adb logcat -d -s AndroidRuntime:E System.err:W ktor:V SQLiteDatabase:W *:E | Select-Object -Last 80
  ```
- **Backend FastAPI / Priority / Auth / WS logs**:
  ```powershell
  docker compose logs --tail=80 backend
  ```

### 5. ARTEMIS E2E Verification Checklist
Before marking any full-stack fix complete, verify via `mobile_run_task` / `mobile_get_device_state`:
1. **Switch to Live Cloud**: Open **Settings** -> select **Live Cloud Server** (`http://10.0.2.2:8000`) -> save -> verify top bar displays `LIVE · CLOUD`.
2. **Telemetry & Vico Charts**: Check Overview/Floorplan/Plant live metrics and open **Alarms -> Trends** to confirm CHWS vs CHWR, Chiller `kW/TR`, and Zone Temp & RH Vico charts render.
3. **RBAC & Priority 8 Safety**: Switch role to `Mechanic` (confirm P8 locked), switch to `Plant Engineer`, issue a bounded P8 override (`30m`/`1h`/`4h`), confirm backend updates & audit log records it, then relinquish P8.
4. **Offline Outbox & Control Block**: Toggle `OFFLINE` -> confirm Equipment Detail locks P8 actuation immediately; create a Work Order or Ack in Field Ops -> toggle back Online -> verify Room outbox drains to FastAPI (`POST /api/v1/tickets`).
