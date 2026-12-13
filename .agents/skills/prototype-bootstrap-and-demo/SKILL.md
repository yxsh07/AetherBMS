---
name: prototype-bootstrap-and-demo
description: Autonomous bootstrap and one-prompt startup skill for AI coding agents (Antigravity, Codex CLI, Claude Code, Cursor) to install all AetherBMS prototype dependencies, clone and configure IBPSA BOPTEST on port 8001, install Android SDK cmdline-tools and the Pixel_8_API_34 emulator headlessly, build and launch the APK, and start the full Mentor Demo stack (TimescaleDB, Mosquitto, FastAPI, BOPTEST bridge, Web 2D Twin, and Android Emulator).
---

# AetherBMS Prototype Bootstrap & One-Prompt Mentor Demo

Use this skill whenever a user asks to set up the repo on a fresh machine, install the Android emulator, install BOPTEST, or **"run the full prototype / mentor demo"**. Execute installation and startup autonomously using CLI tools without asking the user to click through Android Studio GUI wizards.

---

## 1. Prerequisites Check

Verify core tools first before installing anything:

```bash
docker --version
docker compose version
git --version
python3 --version   # or python --version (requires >= 3.11)
node --version      # requires >= 20
java -version       # requires JDK 17 or 21 (Temurin 21 recommended)
```

Ensure host virtualization is available for x86_64 Android emulators (Linux: `/dev/kvm`; Windows: Windows Hypervisor Platform / WHPX; macOS Apple Silicon: use `arm64-v8a` system image instead of `x86_64`).

---

## 2. Backend, Database, Broker & `.env`

From repository root (`AetherBMS/`):

```bash
cp .env.example .env
docker compose up -d --build
```

Wait until FastAPI reports healthy and connected to Mosquitto:

```bash
curl -s http://localhost:8000/health
# Expected: {"status":"ok","mqtt_connected":true,"ws_clients":0}
```

---

## 3. Simulation Dependencies (`sim-adapter/` + IBPSA BOPTEST)

### A. Python Adapter Virtual Environment

```bash
python -m venv sim-adapter/.venv
# Windows: sim-adapter\.venv\Scripts\python.exe -m pip install -r sim-adapter/requirements.txt
# Linux/macOS: sim-adapter/.venv/bin/python -m pip install -r sim-adapter/requirements.txt
```

### B. Clone & Configure IBPSA BOPTEST on Host Port `8001`

IBPSA BOPTEST defaults to port `8000`, which collides with FastAPI (`8000`). Map BOPTEST web to `8001` via an override file:

```bash
git clone https://github.com/ibpsa/project1-boptest.git boptest-upstream
cat << 'EOF' > boptest-upstream/docker-compose.override.yml
services:
  web:
    ports: !override
      - "8001:8000"
EOF
cd boptest-upstream
docker compose up -d web worker provision
cd ..
```

Verify BOPTEST exposes `multizone_office_simple_air`:

```bash
curl -s http://localhost:8001/testcases
```

*(Note: If Docker images fail due to transient slow network during `boptest-upstream` build, use `docker compose build worker` or fall back to `--mode mock-physics` for instant zero-container demos.)*

### C. Start Simulation Bridge Daemon

- **BOPTEST mode (full Modelica physics)**:
  ```bash
  # Keep running in background:
  sim-adapter/.venv/bin/python -u sim-adapter/boptest_bridge.py --mode boptest --boptest-url http://localhost:8001 --tick-interval 3.0
  ```
  Wait ~2.5–3 minutes on first boot for BOPTEST `peak_cool_day` 7-day FMU warmup (`PUT /scenario/{testid}`) to complete and start emitting `POST /advance/{testid}` (`200 OK`) ticks.
- **Fast Mock Physics fallback (instant startup)**:
  ```bash
  sim-adapter/.venv/bin/python -u sim-adapter/boptest_bridge.py --mode mock-physics --tick-interval 2.5
  ```

---

## 4. Web 2D Digital Twin (`web-2d-twin/`)

```bash
cd web-2d-twin
npm ci
# Start Vite dev server in background on port 5173:
npm run dev -- --host 127.0.0.1 --port 5173
```

Verify `http://127.0.0.1:5173` responds `HTTP 200`.

---

## 5. Headless Android SDK & `Pixel_8_API_34` Emulator Install (Agent-Driven)

Do NOT ask the user to install Android Studio unless GUI inspection is requested. Install SDK command-line tools, emulator, and the exact `Pixel_8_API_34` AVD cleanly via CLI:

### Target AVD Spec (Matches Reference Prototype Environment)
- **AVD Name**: `Pixel_8_API_34`
- **Device Profile**: `pixel_8`
- **System Image**: `system-images;android-34;google_apis;x86_64` (Android 14 / API 34, or `arm64-v8a` on Apple Silicon)
- **RAM**: `2048 MB` (`2G`)
- **SDK Compile/Build Tools**: `platform-tools`, `emulator`, `platforms;android-36`, `build-tools;36.0.0`

### Non-Interactive Install Commands

1. If Android SDK Command-Line Tools (`sdkmanager`) are not installed yet, download the Google Android `commandlinetools` archive into `$ANDROID_HOME/cmdline-tools/latest/` (Windows: `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest\`; Linux: `~/Android/Sdk/cmdline-tools/latest/`).
2. Accept licenses and install required SDK packages:
   ```bash
   # Windows PowerShell: $sdk = "$env:LOCALAPPDATA\Android\Sdk"
   # Linux/macOS:        sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
   yes | sdkmanager --licenses
   sdkmanager "platform-tools" "emulator" "platforms;android-36" "build-tools;36.0.0" "system-images;android-34;google_apis;x86_64"
   ```
3. Create the `Pixel_8_API_34` AVD cleanly:
   ```bash
   echo "no" | avdmanager create avd --force -n Pixel_8_API_34 -k "system-images;android-34;google_apis;x86_64" --device "pixel_8"
   ```
4. Start the emulator in the background (never run `emulator` in a foreground blocking shell call):
   - **Windows PowerShell**:
     ```powershell
     Start-Process "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -ArgumentList "-avd","Pixel_8_API_34","-no-snapshot-load","-gpu","auto"
     ```
   - **Linux/macOS**:
     ```bash
     nohup emulator -avd Pixel_8_API_34 -no-snapshot-load -gpu auto >/tmp/aetherbms_emulator.log 2>&1 &
     ```
5. Wait until Android completes boot:
   ```bash
   adb wait-for-device
   # Poll until sys.boot_completed equals 1
   adb shell getprop sys.boot_completed
   ```

### Build, Install & Launch AetherBMS APK

Generate disposable `mobile-android/debug.keystore` if absent (required by `app/build.gradle.kts` `debugConfig`):

```bash
cd mobile-android
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -v -keystore debug.keystore \
    -alias androiddebugkey -storepass android -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi
./gradlew installDebug --no-daemon
adb shell monkey -p com.aistudio.aetherbms.hxkprv -c android.intent.category.LAUNCHER 1
```

*(Note: Inside Android Emulator, configure Backend URL to `http://10.0.2.2:8000`, or `http://10.0.2.2:8080` if host port `8000` is reserved by another tool.)*

---

## 6. Post-Boot Verification Checklist Before Handing Over to User

Report status to the user only after verifying ALL five endpoints/devices live:
1. `http://localhost:8000/health` returns `{"status":"ok","mqtt_connected":true,...}`.
2. `http://localhost:8001/testcases` lists `multizone_office_simple_air` (and bridge logs show `POST /advance/... 200 OK` if using BOPTEST, or mock ticks).
3. `http://127.0.0.1:5173` serves the React Web 2D Twin (`HTTP 200`).
4. `adb devices` lists `emulator-5554 ... device` and `com.aistudio.aetherbms.hxkprv/com.example.MainActivity` is running cleanly.
5. Hand the user demo credentials: `engineer@hospital.demo` / `demo-pass` (PIN `1234`), `mechanic@hospital.demo`, `admin@hospital.demo`.
