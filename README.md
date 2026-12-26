# OBD Pulse

Offline-first OBD-II app for Android. It reads live data from a car through an
ELM327 Bluetooth Low Energy (BLE) adapter. It also reads and clears fault
codes, keeps a service (maintenance) tracker and records trips. The app needs
no account and no internet connection.

Current version: **2.10.0** (versionCode 14).

## Download

- APK: [OBD-Pulse-v2.10.0.apk](releases/download/v2.10.0/OBD-Pulse-v2.10.0.apk) on the
  [v2.10.0 release](releases/tag/v2.10.0).
- The APK is signed (certificate CN=OBD Pulse) and is the `full` build only.
  A separate mock demo app is not part of this release.

## Screenshots

These pictures are rendered from the app UI with sample data. They are not
readings from a real car.

| | | | |
|---|---|---|---|
| <img src="docs/screenshots/key_switch.png" width="180" alt="Key switch" /> | <img src="docs/screenshots/overview.png" width="180" alt="Overview" /> | <img src="docs/screenshots/diagnostics.png" width="180" alt="Diagnostics" /> | <img src="docs/screenshots/service.png" width="180" alt="Service" /> |
| Key switch | Overview | Diagnostics | Service |
| <img src="docs/screenshots/tools.png" width="180" alt="Tools" /> | <img src="docs/screenshots/trips.png" width="180" alt="Trips" /> | <img src="docs/screenshots/settings.png" width="180" alt="Settings" /> | <img src="docs/screenshots/hud.png" width="180" alt="HUD" /> |
| Tools | Trips | Settings | HUD |

More pictures are in [docs/screenshots](docs/screenshots): landscape views and
the start button animation.

## Features and functions

- **Key switch (start screen)**: one drawn start button. Tap it to open the
  dashboard.
- **Overview**: live speed, RPM, gear estimate, coolant temperature, battery
  voltage, adapter state and a quick fault scan card. A HUD screen shows large
  speed and RPM for the windscreen.
- **Diagnostics**: read stored (Mode 03), pending (Mode 07) and permanent
  (Mode 0A) fault codes. It shows plain-language descriptions from an offline
  fault-code database, plus readiness, freeze frame (Mode 02), VIN and ECU
  info (Mode 09). Clear codes (Mode 04) asks for confirmation and checks the
  reply. The app sends only standard OBD-II commands. It never sends maker
  reset or programming commands.
- **Service (maintenance tracker)**:
  - Odometer: auto mode adds distance from speed while connected; manual mode
    lets you type the value. The edit dialog sets the value.
  - Five items: engine oil, tire rotation, air filter, brake check, coolant.
  - Mark done: a confirm dialog sets "last done" to now at the current
    odometer.
  - Custom range: set distance (km or mi) and days per item. Clear a field to
    use the default.
  - Alert banner: shows items that are due soon or due now.
- **Tools**: battery test (average, min and max voltage), 0-100 km/h test, HUD.
- **Trips**: trip start/stop, distance, average speed, fuel cost (you enter
  the fuel price), trend graph and trip history.
- **Settings**: alerts on/off, metric/imperial, dashboard display and
  background (built-in gradients or a picture from the phone), customize live
  details, refresh paired devices, disconnect, lock app.

## Compatible devices

- **Phone**: Android 8.0 (API 26) or newer with Bluetooth Low Energy. The app
  uses BLE only.
- **Adapter**: ELM327 Bluetooth Low Energy adapter (BLE 4.0) with a write and
  a notify characteristic. Known types: FFE0/FFE1, FFF0/FFF1, 18F0/2AF0 and
  Nordic UART.
  - Classic Bluetooth (SPP) ELM327 adapters are **not** supported.
  - Use a good quality adapter. Some cheap clones do not answer all commands.
- **Car**: a car with a standard 16-pin OBD-II port (usually under the
  dashboard on the driver side). The car must use an OBD-II protocol that the
  ELM327 adapter supports (CAN or older).
- Some cars do not report every value (for example transmission temperature).
  Then the app shows `--`.

## Short instructions

1. Plug the ELM327 BLE adapter into the car OBD-II port.
2. Turn the ignition to ON (engine running is fine).
3. Install `OBD-Pulse-v2.10.0.apk` on the phone (allow install from this
   source when Android asks).
4. Open OBD Pulse and tap the start button.
5. On the phone, pair the adapter in Android Bluetooth settings, or tap
   **Scan BLE** in the app and pick the adapter. Allow the nearby-devices
   permission when asked.
6. Tap **Connect**. The adapter LED and the Overview data show the link.
7. Open **Service** to set the odometer and the maintenance items:
   - Tap the pencil to edit the odometer.
   - Tap **Manual**/**Auto** to change how the odometer counts.
   - Tap the check button to mark an item done (confirm in the dialog).
   - Tap the pencil on a card to set a custom range.
8. Open **Diagnostics** and tap the scan button to read codes. **Clear fault
   codes** asks for confirmation first.

## Build from source

Needs JDK 17 and Android SDK 35.

```bash
# Offline fault-code asset (needs internet; not stored in git)
python3 tools/build_dtc_asset.py

# Unit tests (both flavors)
./gradlew testFullDebugUnitTest testMockDebugUnitTest

# Signed release APK (needs release.keystore and the default passwords
# in app/build.gradle.kts, or pass -Pobdpulse.storePassword=... etc.)
./gradlew assembleFullRelease
```

The release APK is written to
`app/build/outputs/apk/full/release/app-full-release.apk`.

The GitHub workflow `.github/workflows/android.yml` builds the debug APK on
each push to `main`.

To render the pictures in `docs/screenshots`, run:

```bash
./gradlew testFullDebugUnitTest --tests "com.example.obdpulse.ui.ScreenshotRenderTest"
# output goes to screenshots/
```

## Not verified

The build, the unit tests and the dialogs were checked in an Android emulator
with the Android 35 system image. A real car, a physical ELM327 adapter and
live readings were not tested here.

## Credits

See [ASSETS_CREDITS.md](ASSETS_CREDITS.md).
