# GS37 HeroLauncher — Native Android 0.1.2

This is the native Android companion to the Unity package in this repository. It is a separate Java/Gradle application; it does not require Unity, Android Studio, AndroidX, or any game engine. Its source folder ends in `~` to keep native implementation files outside Unity's package asset import.

## Prototype features

- Ordinary app launch and optional Android Home launcher registration (user chooses the default).
- Home screen with device-local clock, date, battery percentage, and lightweight original Scout placeholder animation.
- App drawer for launchable installed apps, Android Settings, and a way to change the default Home app.
- Hardware catalog through Android SensorManager; metadata only, no measurement or permission request.
- Input test with app-visible key codes, scan codes and scroll-axis data; explicitly copy or clear.
- No INTERNET permission, automatic upload, background collection, forced default launcher, root, or USB requirement.

The hero is a replaceable placeholder, not a completed RPG character or gameplay system. Add your own transparent sprite images as `app/src/main/assets/hero/idle_000.png`, `idle_001.png`, etc. Up to 24 decoded frames are used and large images are downsampled. The animation requests about 12 FPS only while the Home view is visible and focused.

## Physical controls (GS37)

The tested hardware has a combined Power/Screen/Home button and a rotary dial which can be pressed (Back or app drawer depending on the current system screen).

- Power, screen on/off, and Home remain controlled by Android. They are not intercepted.
- With Hero Launcher selected as the default Home app, a normal Android Back event opens the app drawer from Home; Back from the drawer returns to Home. Back from Hardware/Input returns to Settings. In ordinary app mode, Back from Home exits normally.
- Standard Android rotary encoder `ACTION_SCROLL` / `AXIS_SCROLL` events scroll the app list and settings/hardware pages. Vendor-specific keycodes or rotary direction are not assumed; test both directions.
- In Input test rotate clockwise/counterclockwise, then press the dial. If the press navigates back, reopen Input test: the recent log is retained until the process ends or Clear is tapped. Copy the log for analysis. System-reserved buttons may not be delivered to the app.

The tested GS37 emits `KEYCODE_DPAD_UP` (scan 103) and `KEYCODE_DPAD_DOWN` (scan 108) when rotating its dial, `KEYCODE_BACK` for short Back, and `KEYCODE_F9` (scan 67) when Back is held and the firmware starts screenshot capture. Repeats increase while held. These observations apply to the tested firmware; other variants may differ.

### Screenshot protection (0.1.2)

- The launcher sets Android's `FLAG_SECURE` on its Activity window from creation, to prevent normal screen captures and non-secure display mirroring from exposing launcher content.
- All F9 events delivered to the launcher are consumed (down, repeats and up). Input test retains down/repeat events with `[consumed]`, including F9 received after a Back callback navigates away. Short Back navigation and other input paths are unchanged.
- This is app-window protection, not a device-wide screenshot toggle. Vendor firmware may still intercept the shortcut before the app, show a screenshot notification, save a blank capture, or implement privileged capture differently. External apps and Android Settings are not protected by this Activity flag.
- On the watch, open Input test, hold Back, check the F9 log and repeat count, and verify the screenshot is rejected or contains no launcher content. Also test on Home and with short Back. Physical-device validation remains pending.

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

| Capability | Unity (root) | Native 0.1.2 |
| --- | --- | --- |
| Sensor IDs and scan | `Runtime/GS37SensorInfo.cs`, `GS37SensorManager.cs` | `GS37SensorCatalog.java` (metadata) |
| HEART_RATE 65599, SPO2 65596, VP 65598 | `GS37Health.cs` | Constants/reference only; decoding and runtime sampling not ported yet |
| Accelerometer-based steps | `GS37StepEstimator.cs`, `GS37StepCounter.cs` | Planned; use Unity algorithm and physical-device calibration as references |
| Rotary dial/back button | Not mapped | Input test plus provisional standard Back/rotary handling; vendor mapping not assumed |
| Launcher | Unity diagnostic panel only | Home registration, app drawer, native hero view |

See [root README](../README.md) for detailed sensor semantics and Unity APIs. Build and test the native APK on the actual watch before enabling the default Home role. Android 8.1 vendor firmware may intercept physical buttons, have a restricted Home picker, or prevent changing the launcher. The system's lock screen and system navigation are not replaced.

## Development milestones

- 0.1.0: Launcher feasibility and input/sensor discovery.
- 0.1.1: Context-aware standard Back/drawer action and standard rotary scrolling.
- 0.1.2: Consume app-visible F9 long-Back screenshot events and secure launcher window content.
- Next: Native sensor live streams, step estimator port, saved hero progression, population of an original hero asset library.
- Later: optional foreground activity tracking with appropriate lifecycle and battery tests.
