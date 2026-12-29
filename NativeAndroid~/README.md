# GS37 HeroLauncher — Native Android 0.1.5

This is the native Android companion to the Unity package in this repository. It is a separate Java/Gradle application; it does not require Unity, Android Studio, AndroidX, or any game engine. Its source folder ends in `~` to keep native implementation files outside Unity's package asset import.

## Prototype features

- Ordinary app launch and optional Android Home launcher registration (user chooses the default).
- Home screen with device-local clock, date, battery percentage, and lightweight original Scout placeholder animation.
- App drawer for launchable installed apps, Android Settings, and a way to change the default Home app.
- Hardware catalog through Android SensorManager (metadata) and an explicit user-started accelerometer step estimate that can run with the screen off.
- Input test with app-visible key codes, scan codes and scroll-axis data; explicitly copy or clear.
- No INTERNET permission, automatic upload, forced default launcher, root, or USB requirement. Step tracking in the background is explicitly started/stopped by the user.

The hero is a replaceable placeholder, not a completed RPG character or gameplay system. Add your own transparent sprite images as `app/src/main/assets/hero/idle_000.png`, `idle_001.png`, etc. Up to 24 decoded frames are used and large images are downsampled. The animation requests about 12 FPS only while the Home view is visible and focused.

## Physical controls (GS37)

The tested hardware has a combined Power/Screen/Home button and a rotary dial which can be pressed (Back or app drawer depending on the current system screen).

- Power, screen on/off, and Home remain controlled by Android. They are not intercepted.
- With Hero Launcher selected as the default Home app, a normal Android Back event opens the app drawer from Home; Back from the drawer returns to Home. Back from Hardware/Input returns to Settings. In ordinary app mode, Back from Home exits normally.
- Standard Android rotary encoder `ACTION_SCROLL` / `AXIS_SCROLL` events scroll the app list and settings/hardware pages. Vendor-specific keycodes or rotary direction are not assumed; test both directions.
- In Input test rotate clockwise/counterclockwise, then press the dial. If the press navigates back, reopen Input test: the recent log is retained until the process ends or Clear is tapped. Copy the log for analysis. System-reserved buttons may not be delivered to the app.

The tested GS37 emits `KEYCODE_DPAD_UP` (scan 103) and `KEYCODE_DPAD_DOWN` (scan 108) when rotating its dial, `KEYCODE_BACK` for short Back, and `KEYCODE_F9` (scan 67) when Back is held and the firmware starts screenshot capture. Repeats increase while held. These observations apply to the tested firmware; other variants may differ.

### Screenshots and long Back (0.1.3)

- Long Back/F9 is reserved for the GS37 firmware's standard screenshot action; HeroLauncher does not bind or consume it.
- The Activity no longer sets `FLAG_SECURE`, so normal Android screenshot and screen-sharing behavior is available subject to device policy. Input test logs app-visible key events without taking ownership of the screenshot shortcut.
- Short Back navigation, rotary scrolling and Power/Home handling are unchanged. Verify on the physical watch that a long Back captures the launcher and short Back still navigates correctly.

## Native step counter (0.1.4)

Open **Settings > Activity** and tap **Start**. The native service listens to accelerometer type 1 at a requested 25 Hz (40,000 microseconds) and feeds ordered sensor timestamps to the Java port of the existing Unity `GS37StepEstimator`. This works without a hardware step counter. It uses orientation-independent magnitude, filtering, hysteresis and cadence confirmation rather than assuming each movement is a step. The actual frequency depends on firmware.

- The page shows estimated steps, sample count, estimated frequency, sensitivity threshold, sensor name, magnitude and registration status. **Copy** exports this summary explicitly. No raw event history is stored.
- Use **More sensitive** (lower threshold) or **Less sensitive** (higher threshold), and **Reset** to clear the in-memory count. The home screen shows the session total. Start/Stop and sensitivity controls are manual; there is no automatic collection.
- **0.1.5 screen-off fix:** a user-started foreground service owns the accelerometer listener and a partial CPU wake lock. The display can turn off, UI polling stops on Activity pause, and sampling continues independently subject to Android/firmware. A persistent foreground notification offers Stop. Tap **Stop** in the app or notification to unregister the listener and release the wake lock. Active recording can increase battery drain. The service is not restarted automatically after Android kills the process or a reboot; in-memory totals are retained only while the process survives, including Activity recreation. The Activity no longer stops the service on pause/destroy. On Android 14+, the health foreground service requires Activity Recognition permission; on Android 13+, notification permission is optional and requested before starting. The tested GS37 Android 8.1 needs no runtime permission for this raw accelerometer session. The Activity report shows whether the CPU wake lock is held. Vendor power management may still interrupt sampling; validate on the real watch.
- The build runs standalone JVM regression checks on synthetic stationary, periodic, isolated-movement and interrupted signals, invalid events and reset behavior. Device testing is still required: wrist gestures and sampling can affect the estimates. Test at rest and count a known walk manually. This is an experimental game input, not a medical or precision fitness measurement.

Implementation: `GS37StepService.java`, `GS37StepCounter.java` and `GS37StepEstimator.java`. The algorithm is ported from our Unity implementation, without importing VitalWear code, firmware, DIM assets, or Wear OS libraries. [VitalWear](https://github.com/cfogrady/VitalWear) is a design reference for separating activity tracking from future gameplay, training and persistence.

## Build in GitHub Actions

1. Open the repository's **Actions** tab.
2. Select **GS37 Native Android APK** and **Run workflow**. Changes under this folder also trigger a build on main.
3. On a successful run, download **GS37HeroLauncher-APK** under Artifacts and extract the APK.
4. Transfer to the GS37 using Bluetooth or another trusted method and open the APK in File Manager.
5. Start Hero Launcher as an ordinary app first. Test Apps, Android Settings and Input test before selecting it as default Home.
6. In Hero Launcher: **Settings > Choose default Home**. If firmware exposes the picker, select Hero Launcher. Use the same setting to return to the original launcher. If blocked by firmware, continue using the app in ordinary app mode; do not disable the stock launcher.

Build settings: JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, compile SDK 35, min SDK 27. The Java-only APK does not contain architecture-specific native libraries; it is intended to support the tested 32-bit GS37 on Android 8.1.

### APK signing

The default workflow builds a debug APK. A fresh runner can generate a different debug signing key, so subsequent debug APKs might not install as updates. If needed, test the first APK before selecting it as your permanent launcher. Do not uninstall a launcher with valuable local data just to work around a signature mismatch.

To make consistent signed release builds, the repository owner can create their own release signing keystore and configure four repository Actions secrets:

- `GS37_KEYSTORE_BASE64`: base64 of the keystore file
- `GS37_STORE_PASSWORD`
- `GS37_KEY_ALIAS`
- `GS37_KEY_PASSWORD`

Choose the `signed_release` input on a manual workflow run. Keep the private signing key backed up securely; do not commit it or its passwords to Git.

## Offline/local build (optional)

With the Android command-line SDK installed, JDK 17 and Gradle 8.9 available:

```sh
gradle :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Shared reference and parity

The Unity UPM root and the native application have independent versions and build pipelines. Keep firmware findings consistent across implementations; do not copy physiological values from private diagnostic reports into the source tree.

| Capability | Unity (root) | Native 0.1.5 |
| --- | --- | --- |
| Sensor IDs and scan | `Runtime/GS37SensorInfo.cs`, `GS37SensorManager.cs` | `GS37SensorCatalog.java` (metadata) |
| HEART_RATE 65599, SPO2 65596, VP 65598 | `GS37Health.cs` | Constants/reference only; decoding and runtime sampling not ported yet |
| Accelerometer-based steps | `GS37StepEstimator.cs`, `GS37StepCounter.cs` | Java estimator + screen-off foreground service, physical calibration pending |
| Rotary dial/back button | Not mapped | Input test plus provisional standard Back/rotary handling; vendor mapping not assumed |
| Launcher | Unity diagnostic panel only | Home registration, app drawer, native hero view |

See [root README](../README.md) for detailed sensor semantics and Unity APIs. Build and test the native APK on the actual watch before enabling the default Home role. Android 8.1 vendor firmware may intercept physical buttons, have a restricted Home picker, or prevent changing the launcher. The system's lock screen and system navigation are not replaced.

## Development milestones

- 0.1.0: Launcher feasibility and input/sensor discovery.
- 0.1.1: Context-aware standard Back/drawer action and standard rotary scrolling.
- 0.1.2: Experimental screenshot blocking (superseded).
- 0.1.3: Restore native screenshot access; leave long Back/F9 to Android.
- 0.1.4: Foreground accelerometer step estimate, Activity screen, synthetic regression checks and home session count.
- 0.1.5: User-started foreground service and partial wake lock for screen-off tracking; no algorithm retuning.
- Next: Native health sensor live streams, saved hero progression, population of an original hero asset library.
- Later: optional foreground activity tracking with appropriate lifecycle and battery tests.
