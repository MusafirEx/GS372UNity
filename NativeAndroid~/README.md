# GS37 HeroLauncher — Native Android 0.1.0

This is the native Android companion to the Unity package in this repository. It is a separate Java/Gradle application; it does not require Unity, Android Studio, AndroidX, or any game engine. Its source folder ends in `~` to keep native implementation files outside Unity's package asset import.

## Prototype features

- Ordinary app launch and optional Android Home launcher registration (user chooses the default).
- Home screen with device-local clock, date, battery percentage, and lightweight original Scout placeholder animation.
- App drawer for launchable installed apps, Android Settings, and a way to change the default Home app.
- Hardware catalog through Android SensorManager; metadata only, no measurement or permission request.
- Input test with app-visible key codes, scan codes and scroll-axis data; explicitly copy or clear.
- No INTERNET permission, automatic upload, background collection, forced default launcher, root, or USB requirement.

The hero is a replaceable placeholder, not a completed RPG character or gameplay system. Add your own transparent sprite images as `app/src/main/assets/hero/idle_000.png`, `idle_001.png`, etc. Up to 24 decoded frames are used and large images are downsampled. The animation requests about 12 FPS only while the Home view is visible and focused.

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

| Capability | Unity (root) | Native 0.1.0 |
| --- | --- | --- |
| Sensor IDs and scan | `Runtime/GS37SensorInfo.cs`, `GS37SensorManager.cs` | `GS37SensorCatalog.java` (metadata) |
| HEART_RATE 65599, SPO2 65596, VP 65598 | `GS37Health.cs` | Constants/reference only; decoding and runtime sampling not ported yet |
| Accelerometer-based steps | `GS37StepEstimator.cs`, `GS37StepCounter.cs` | Planned; use Unity algorithm and physical-device calibration as references |
| Rotary dial/back button | Not mapped | Input test captures app-visible events; mapping not assumed |
| Launcher | Unity diagnostic panel only | Home registration, app drawer, native hero view |

See [root README](../README.md) for detailed sensor semantics and Unity APIs. Build and test the native APK on the actual watch before enabling the default Home role. Android 8.1 vendor firmware may intercept physical buttons, have a restricted Home picker, or prevent changing the launcher. The system's lock screen and system navigation are not replaced.

## Development milestones

- 0.1.0: Launcher feasibility and input/sensor discovery.
- Next: Native sensor live streams, step estimator port, saved hero progression, population of an original hero asset library.
- Later: optional foreground activity tracking with appropriate lifecycle and battery tests.
