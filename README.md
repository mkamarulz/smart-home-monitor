# Smart Home Monitor

An Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, and **Eclipse Paho MQTTv3** for real-time temperature/humidity monitoring and confirmation-gated appliance control.

---

## Features

- **Dashboard**: Live Temperature (`°C`) and Humidity (`%`) cards with arc gauges, last-reading timestamp with live relative age, broker connection status indicator, high-temperature alert banner (default limit `35.0 °C`), and a custom Canvas chart of the **last 30 readings** (Both / Temp / Humidity filter + dashed threshold line).
- **Controls**: Confirmation-gated switches for **Light**, **Fan**, and **Appliance Socket**. Each switch shows **`Waiting`** until the first retained `/state` message arrives, disables while disconnected, and only changes position **after** the device confirms the new state over MQTT.
- **MQTT Reliability**: Uses `org.eclipse.paho.client.mqttv3:1.2.5` with `isAutomaticReconnect = true` and automatic resubscription to all sensor and state topics inside `MqttCallbackExtended.connectComplete`.
- **Encrypted Settings**: Host, port, TLS on/off, username, password, root topic, temperature alert threshold, and Demo Mode are persisted locally on device. Passwords are encrypted at rest using **Android Keystore (`AES/GCM/NoPadding`, 256-bit)** and excluded from Android Auto Backup (`backup_rules.xml` & `data_extraction_rules.xml`).
- **Safety & Resilience**:
  - Readings are marked **`Stale`** if none arrive for **30 seconds**.
  - Malformed, empty, non-JSON, or out-of-range MQTT messages are safely ignored and logged without crashing.
  - On-screen **High Temperature Alert** triggers when live temperature exceeds the configured threshold.
  - Built-in **Demo Mode** simulates sensor readings, retained initial states, and realistic confirmation latency without requiring hardware.

---

## Required Permissions & Dependencies

### AndroidManifest.xml
```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

### Key Gradle Dependencies (`gradle/libs.versions.toml` / `app/build.gradle.kts`)
- `org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5` — pure-Java MQTT v3.1.1 client with automatic reconnect & TLS
- Jetpack Compose Material 3 (`androidx.compose.material3`) + Material Icons Extended
- `androidx.lifecycle:lifecycle-viewmodel-compose` & `lifecycle-runtime-compose`
- `org.jetbrains.kotlinx:kotlinx-coroutines-android` & `kotlinx-coroutines-core`
- Bundled local typography (`res/font/`): `Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`

---

## MQTT Topic Contract

| Topic Pattern | Direction | QoS | Retained | Payload Format |
|---|---|---|---|---|
| `{root}/sensor` | Device → App (SUB) | 1 | Optional | JSON: `{"t":29.4,"h":71}` |
| `{root}/light/set` | App → Device (PUB) | 1 | No | `"ON"` or `"OFF"` |
| `{root}/light/state` | Device → App (SUB) | 1 | **Yes** | `"ON"` or `"OFF"` |
| `{root}/fan/set` | App → Device (PUB) | 1 | No | `"ON"` or `"OFF"` |
| `{root}/fan/state` | Device → App (SUB) | 1 | **Yes** | `"ON"` or `"OFF"` |
| `{root}/socket/set` | App → Device (PUB) | 1 | No | `"ON"` or `"OFF"` |
| `{root}/socket/state` | Device → App (SUB) | 1 | **Yes** | `"ON"` or `"OFF"` |

Defaults:
- **Broker**: `broker.hivemq.com`
- **Port**: `1883` (TCP, testing only) / `8883` (TLS recommended for real use)
- **Root Topic**: `myhome-8421`
- **Temp Alert Limit**: `35.0 °C`

---

## MQTT Architecture Diagram

```text
+-----------------------------------+            +-----------------------------+
|         Smart Home Node           |            |         MQTT Broker         |
|  (ESP32 / DHT22 / 3x Relays)      |            |  broker.hivemq.com:1883/8883|
+-----------------------------------+            +-----------------------------+
| PUB myhome-8421/sensor            | ---------> |                             |
|     {"t":29.4,"h":71}             |            |   Routes & stores retained  |
|                                   |            |   /state messages           |
| SUB myhome-8421/{dev}/set         | <--------- |                             |
|     "ON" | "OFF"                  |            |                             |
|                                   |            |                             |
| PUB myhome-8421/{dev}/state (RET) | ---------> |                             |
|     "ON" | "OFF"                  |            +--------------+--------------+
+-----------------------------------+                           ^
                                                                | TCP / TLS (SSL)
                                                                v
+-----------------------------------------------------------------------------+
|                        Android App (Smart Home Monitor)                     |
|                                                                             |
|  +-----------------------+    +----------------------+    +--------------+  |
|  |   Compose UI (M3)     |    |  SmartHomeViewModel  |    | PahoMqtt     |  |
|  |  - DashboardScreen    |<-->|  - StateFlow<UiState>|<-->| Client       |  |
|  |  - ControlsScreen     |    |  - 30s stale ticker  |    | Auto-reconn  |  |
|  |  - SettingsScreen     |    |  - Confirm timeout   |    | Auto-resub   |  |
|  +-----------------------+    +----------+-----------+    +--------------+  |
|                                          |                                  |
|                     +--------------------+--------------------+             |
|                     v                                         v             |
|         +-----------------------+                 +----------------------+  |
|         |  SettingsRepository   |                 |  DemoMqttSimulator   |  |
|         |  + Android Keystore   |                 |  (No hardware mode)  |  |
|         |    AES-256-GCM pwd    |                 +----------------------+  |
|         +-----------------------+                                           |
+-----------------------------------------------------------------------------+
```

---

## Setup Steps

1. **Open & Run**:
   - Open the project in Android Studio (or run directly in the preview emulator).
   - Default config points to `broker.hivemq.com:1883` with root topic `myhome-8421`.
   - For immediate testing without hardware, tap **Demo** on the Dashboard (or enable **Demo Mode** in Settings).

2. **Test with `mosquitto_pub` / `mosquitto_sub` (No hardware needed)**:
   ```bash
   # Publish a live sensor reading
   mosquitto_pub -h broker.hivemq.com -p 1883 -t "myhome-8421/sensor" \
     -m '{"t":29.4,"h":71}'

   # Publish a high temperature reading to trigger the alert (> 35 °C)
   mosquitto_pub -h broker.hivemq.com -p 1883 -t "myhome-8421/sensor" \
     -m '{"t":36.8,"h":62}'

   # Publish retained initial device states
   mosquitto_pub -h broker.hivemq.com -p 1883 -r -t "myhome-8421/light/state" -m "ON"
   mosquitto_pub -h broker.hivemq.com -p 1883 -r -t "myhome-8421/fan/state" -m "OFF"
   mosquitto_pub -h broker.hivemq.com -p 1883 -r -t "myhome-8421/socket/state" -m "OFF"

   # Watch commands published by the app
   mosquitto_sub -h broker.hivemq.com -p 1883 -t "myhome-8421/+/set" -v
   ```

3. **Connect a Real Broker with TLS**:
   - Open the **Settings** tab.
   - Enter your broker hostname (e.g., HiveMQ Cloud cluster host).
   - Toggle **TLS** ON (port auto-suggests `8883` when switching from `1883`).
   - Enter your **Username** and **Password** (encrypted at rest using Android Keystore AES-256-GCM).
   - Tap **Save & Connect**.

4. **Run Unit / Robolectric Tests**:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

---

## Test Checklist

### Connection & Settings
- [ ] App launches with default broker `broker.hivemq.com`, port `1883`, TLS `OFF`, root topic `myhome-8421`.
- [ ] Status banner transitions `Connecting` → `Connected` on valid broker reachability.
- [ ] Toggling **TLS** switches port between `1883` and `8883` (when using standard defaults).
- [ ] Broker settings (host, port, TLS, username, root topic, temperature alert limit) persist across app restarts.
- [ ] Saved MQTT password is stored as AES-256-GCM ciphertext (`v1:<iv>:<cipher>`) in `smart_home_secure_prefs` and excluded from backups.
- [ ] Invalid port (empty, `0`, or `> 65535`) shows validation error without disconnecting.
- [ ] Turning on **Demo Mode** cleanly starts simulated telemetry and labels the UI `DEMO`.

### Sensor Display & Resilience
- [ ] Publishing `{"t":29.4,"h":71}` updates large Temperature (`29.4 °C`) and Humidity (`71 %`) cards.
- [ ] Last reading timestamp displays both relative age (`Xs ago`) and wall-clock time (`HH:mm:ss`).
- [ ] Chart buffers up to **30** recent samples and supports `Both` / `Temp` / `Humidity` filtering.
- [ ] Leaving sensor silent for **30 seconds** marks readings as **`Stale`** with warning styling.
- [ ] Publishing temperature above threshold (default `35.0 °C`) triggers the on-screen **High Temperature Alert** banner and red dashed threshold line on the chart.
- [ ] Publishing invalid JSON (`{bad json`), missing keys (`{"t":25}`), `NaN`, or out-of-range values (`{"t":999,"h":-5}`) does **not** crash the app and logs a warning in MQTT Activity.

### Switch Control (Confirmation-Gated)
- [ ] Before the first `/state` message arrives, all 3 devices show **`Waiting`**.
- [ ] Retained `"ON"` / `"OFF"` state messages update device switches immediately upon subscription.
- [ ] Toggling **Light**, **Fan**, or **Appliance Socket** publishes `"ON"`/`"OFF"` to `{root}/{device}/set` and shows **`Confirming…`**.
- [ ] Switch visual state does **not** flip until a matching `/state` confirmation message arrives.
- [ ] If no confirmation arrives within 10 seconds, pending spinner clears and reports `"No confirmation received"` while keeping the prior confirmed state.
- [ ] Disconnecting from the broker disables all switches and displays the disconnected notice.

### Automatic Reconnection
- [ ] Dropping network connectivity updates banner to `Reconnecting` and disables switches.
- [ ] Restoring connectivity automatically reconnects via Eclipse Paho (`isAutomaticReconnect = true`).
- [ ] `connectComplete(reconnect = true)` automatically resubscribes to `{root}/sensor` and all `{root}/{light|fan|socket}/state` topics without manual intervention.

---

## CI/CD & Release APK (Android CLI)

Both GitHub Actions workflows use the latest **Android CLI** (`android sdk`, `android build`, `android analyze`) instead of the deprecated `sdkmanager` tool:

- **`.github/workflows/ci.yml`** (*Android CI*): Runs on pushes and pull requests to `main`/`master` and manual dispatch. Installs the Android SDK packages (`platform-tools`, `platforms/android-37`, `build-tools/37.0.0`) with `android sdk install`, executes unit/Robolectric tests with `android build :app:testDebugUnitTest`, builds the debug APK with `android build :app@debug`, analyzes it with `android analyze`, and uploads the APK, `SHA256SUMS.txt`, and `apk-analysis.json`.
- **`.github/workflows/cd.yml`** (*Android CD Release*): Runs on version tag pushes (`v*`) or manual dispatch. Builds a **release-signed APK** when `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` repository secrets are set (falling back to a debug-signed APK with a warning if secrets are absent), runs `android analyze`, generates `SHA256SUMS.txt`, and publishes a GitHub Release via `softprops/action-gh-release@v3`.

### Latest GitHub Action Versions Used
- `actions/checkout@v7`
- `actions/setup-java@v6` (Temurin JDK 21)
- `gradle/actions/setup-gradle@v6` (with `cache-provider: enhanced` via `gradle-actions-caching`, read-only on PRs, `cache-cleanup: on-success`)
- `actions/upload-artifact@v7`
- `softprops/action-gh-release@v3`

### Pre-Built Release Folder
- `release/SmartHomeMonitor-v1.0-debug.apk` — installable APK for immediate testing
- `release/SHA256SUMS.txt` — SHA-256 verification checksum
- `release/README.md` — release signing secret setup instructions

