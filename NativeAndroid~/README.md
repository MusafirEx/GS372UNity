# GS37 HeroLauncher — Native Android 0.1.16

This is the native Android companion to the Unity package in this repository. It is a separate Java/Gradle application; it does not require Unity, Android Studio, AndroidX, or any game engine. Its source folder ends in `~` to keep native implementation files outside Unity's package asset import.

## Prototype features

- Ordinary app launch and optional Android Home launcher registration (user chooses the default).
- GS37 Home with selectable static background and three independently rotating transparent layers behind the supplied six-phase Pteromon evolution line, clock at upper left, battery/date at upper right, hero name at lower left, daily steps at lower right, and a centered horizontal energy bar below pack/phase. No on-screen Apps button; use short Back.
- Reusable rotary menu for launchable installed apps, Settings and manual workout selection. Five visible icons, the supplied white rotary ring and fixed gold logo slot support continuous rotation through any number of entries. Apps, Settings, Workout and Home Background selectors use the same supplied digital background, with smaller selected-name text.
- Hardware catalog through Android SensorManager (metadata) and automatic daily step estimates and manually started workouts that can run with the screen off.
- Input test with app-visible key codes, scan codes and scroll-axis data; explicitly copy or clear.
- No INTERNET permission, automatic upload, forced default launcher, root, or USB requirement. Daily steps run automatically after the launcher is first opened and permission requirements are met; workouts require explicit Start/Stop.

The current hero has six visual forms from user-supplied sprite sheets. Each phase has its own 4×3 transparent atlas under `app/src/packs/<pack-id>/assets/hero/phase_XX/`. Home advances two-frame animations every 250 ms only while visible and focused.

## Physical controls (GS37)

The tested hardware has a combined Power/Screen/Home button and a rotary dial which can be pressed (Back or app drawer depending on the current system screen).

- Power, screen on/off, and Home remain controlled by Android. They are not intercepted.
- A normal Android Back event opens the app drawer from Home in both launcher and ordinary app mode; Back from the drawer returns to Home. Back from Hardware/Input returns to Settings. Android's normal Home/Power buttons remain system-controlled.
- Swipe left on Home for Settings, swipe right in Settings to return. The rotary Apps, Settings and workout selector respond to DPAD_UP/DOWN and Android rotary encoder scroll; tap a visible icon or the center label to open it. The fixed gold logo at the bottom is not clickable. Native rotary encoder scroll still scrolls diagnostic pages. Verify directions on physical devices.
- In Input test rotate clockwise/counterclockwise, then press the dial. If the press navigates back, reopen Input test: the recent log is retained until the process ends or Clear is tapped. Copy the log for analysis. System-reserved buttons may not be delivered to the app.

The tested GS37 emits `KEYCODE_DPAD_UP` (scan 103) and `KEYCODE_DPAD_DOWN` (scan 108) when rotating its dial, `KEYCODE_BACK` for short Back, and `KEYCODE_F9` (scan 67) when Back is held and the firmware starts screenshot capture. Repeats increase while held. These observations apply to the tested firmware; other variants may differ.

### Screenshots and long Back (0.1.3)

- Long Back/F9 is reserved for the GS37 firmware's standard screenshot action; HeroLauncher does not bind or consume it.
- The Activity no longer sets `FLAG_SECURE`, so normal Android screenshot and screen-sharing behavior is available subject to device policy. Input test logs app-visible key events without taking ownership of the screenshot shortcut.
- The app does not intercept long Back/F9. Short Back opens Apps from Home. Verify the new styling and screenshot/navigation on the physical watch; Power/Home handling remains system-controlled.

## Daily steps and manual workouts (0.1.6)

Open the launcher once to enable daily tracking. The Home screen shows today's estimated steps, with the total stored locally and reset when the device's local calendar day changes. Normal Android process restarts and BOOT_COMPLETED can resume daily tracking after initialization (not after a force-stop or if firmware blocks it). Only daily tracking resumes automatically; workouts never auto-start or auto-resume.

Swipe left on Home, open **Settings > Activity**, tap the Workout selector and choose a mode in the rotary menu, and tap **Start workout**. Tap **Stop workout** in the app or notification to end the workout, without stopping daily steps. Only one workout can run at a time; mode selection and sensitivity changes are locked during it. Each new session begins at zero.

| Mode | Unit | Experimental detector |
| --- | --- | --- |
| Walking | steps | Existing magnitude/cadence algorithm |
| Running | steps | Shorter cadence interval and higher step threshold |
| Punching | punches | High-pass acceleration impulse followed by recovery |
| Sit-up | reps | Gravity-direction excursion and return; watch arm held against chest |
| Squat | reps | Motion bout with quiet start and end; pause between reps |
| Push-up | reps | Motion bout with quiet start and end; pause between reps |

Steps during Walking/Running are added to the daily total exactly once. During the four non-step workout modes the daily step estimator is deliberately suspended to avoid counting exercise arm movements as steps; it resumes automatically after Stop. Outside a manually selected workout, the daily estimator runs normally. No automatic activity classification is implemented.

The native foreground service owns one accelerometer listener, requesting 25 Hz (40,000 microseconds), and a partial CPU wake lock even when the display is off. UI polling stops on Activity pause, not sensor collection. Daily tracking is sticky and starts on boot after initialization, but the operating system or OEM firmware can still interrupt or kill the service. The always-on software counter can noticeably increase battery drain, particularly on GS37. This is not a low-power hardware pedometer.

Daily values and step sensitivity are saved in local SharedPreferences at most about every five seconds and on orderly service shutdown. Abrupt process death can lose the latest unsaved steps; an interrupted workout is not resumed and completed workout summaries are retained locally in a bounded history (latest 100 sessions). On Android 14+, Activity Recognition permission is required for the health foreground service; notifications are optional on Android 13+. The tested GS37 Android 8.1 needs no runtime permission for raw acceleration.

### Calibration and CSV

Every rep detector is a provisional estimate, not a calibrated classifier. A wrist-only accelerometer may not reliably observe squat or push-up repetitions; use about one second of stationary starting posture and a brief pause between reps. Punches are detected from the watch-wearing hand only. The requested 25 Hz sampling may miss rapid punches.

Enable **Record sensor CSV** before starting a workout to record timestamp relative to session start, X/Y/Z acceleration (m/s²), mode, workout count, and daily steps. Recording stops at 15,000 samples (about 10 minutes at 25 Hz), but the workout continues. **Export latest CSV** after stopping uses Android's document picker; if the firmware lacks one, the CSV remains private in app storage. A new opted-in recording replaces the previous CSV. **Copy diagnostics** provides counts, measured rate, sensitivity, sensor name and wake lock status. No raw data is uploaded.

Build regression tests include synthetic stationary/noise, walking and running cadence, manual session isolation, midnight rollover, no duplicated daily steps, non-step exclusions, motion bouts, orientation cycles, and sampling gaps. Test the actual watch with 100 walking steps, screen off, then 20 counted repetitions in each workout and compare the CSV. No medical or precision fitness claims are made.

Implementation: `GS37StepService.java`, `GS37BootReceiver.java`, `GS37StepCounter.java`, `GS37ActivityEngine.java`, `GS37StepEstimator.java`, `GS37RepEstimator.java`. No VitalWear code, firmware, DIM assets, or Wear OS libraries are imported.

## GS001 evolution pack (0.1.16)

The existing gs001 pack ID and application ID are retained; at the owner's request the previous Mechanical Scout artwork is replaced by the six supplied sprite sheets. The build includes only this pack, not the repository Texture2D folder or other evolution lines. Each confirmed step earns 1 energy and each non-step workout rep earns 2 energy. Phase-local targets are 500, 1,000, 2,000, 3,500 and 5,000 (12,000 total from Baby I to Ultimate with exact threshold rewards); reaching a target resets the next phase energy to zero (excess in the triggering update is discarded). Ultimate is MAX.

Private progress is stored in `files/Heroes/gs001.dat` using AES-GCM with a separate Android Keystore key and authenticated pack ID. Global daily counts remain separate. The prior dim086 trial save is not read, migrated, or deleted by the GS001 version; it starts fresh. Reinstall with matching pack, app data and signing identity to resume that pack. No import/export is provided. The app does not overwrite unreadable saves; a status is displayed in Activity diagnostics. Abrupt process death can lose pending unsaved energy (normally flushed every five seconds, on phase change and on orderly stop). The GS37 firmware's Keystore must be tested. App updates with identical signing identity preserve saves; uninstall/clear data deletes them.

`gradle -Pgs37Pack=gs001 :app:assembleDebug` builds the sole current pack. The tagged trial prerelease can be published through the workflow. The replacement atlases and portraits are in `app/src/packs/gs001/assets/hero/phase_XX/`.

## GS37 UI skin (0.1.13)

The shared launcher assets in `app/src/main/assets/ui/` are separate from `gs001` hero progression. The supplied images are bundled unchanged:

- `home/rotary-3.webp`, `home/rotary-2.webp`, `home/rotary-1.webp`: supplied 512 × 512 transparent Home ring layers, rendered back-to-front on matching square bounds behind the hero, at +6°, −8°, +4° per second respectively. Position uses one monotonic timestamp per frame; drawing stops when Home is hidden, unfocused or paused. The obsolete single Home ring is removed from the active APK.
- `home/background-1.webp`, `home/background-2.webp`, `home/background-3.webp`: selectable Red, Gold and Blue static backgrounds, fit-centered without stretching or cropping. Open **Settings > Background**, select the color, and return directly to Home. Selection is remembered in separate local UI preferences (default Red); the hero save is not modified.
- `drawer.webp`: shared digital background for App Drawer, Settings and Workout selector. The two obsolete static backgrounds are not bundled.
- `rotary-ring.webp`: supplied transparent white ring, downsampled at decode time.
- `rotary-logo.webp`: fixed gold logo replacing the previous black hidden slot.
- `airstrike.ttf`: supplied Airstrike Regular version 1.1 (2025), used for the clock, hero name, menu labels, headings and buttons. It includes common punctuation such as colon and percent; Android sans-serif fallback handles other unsupported glyphs. Small statistics and diagnostics remain system-font text. See the author's noncommercial terms in the bundled font credits; commercial use requires separate consent.

Font attribution and license metadata are included in `ui/FONT-CREDITS.txt` and About. The ring/logo remain non-interactive where appropriate; no screenshot suppression has been added. The design targets the physically validated GS37 rounded-square firmware. Round-screen testing is not a priority. The new skin still needs physical testing.

## Build in GitHub Actions

1. Open the repository's **Actions** tab.
2. Select **GS37 Native Android APK** and **Run workflow**. Changes under this folder also trigger a build on main.
3. On a successful run, download **GS37HeroLauncher-APK** under Artifacts and extract the APK.
4. Transfer to the GS37 using Bluetooth or another trusted method and open the APK in File Manager.
5. Start Hero Launcher as an ordinary app first. Test Apps, Android Settings and Input test before selecting it as default Home.
6. In Hero Launcher: **Settings > Default Launcher** (swipe left on Home). If firmware exposes the picker, select Hero Launcher. Use the same setting to return to the original launcher. If blocked by firmware, continue using the app in ordinary app mode; do not disable the stock launcher.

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

| Capability | Unity (root) | Native 0.1.16 |
| --- | --- | --- |
| Sensor IDs and scan | `Runtime/GS37SensorInfo.cs`, `GS37SensorManager.cs` | `GS37SensorCatalog.java` (metadata) |
| HEART_RATE 65599, SPO2 65596, VP 65598 | `GS37Health.cs` | Constants/reference only; decoding and runtime sampling not ported yet |
| Accelerometer-based steps | `GS37StepEstimator.cs`, `GS37StepCounter.cs` | Java estimator + automatic daily steps, six manual workout modes and optional CSV; physical calibration pending |
| Rotary dial/back button | Not mapped | Input test plus GS37 DPAD and standard rotary encoder navigation; 0.1.8 physical validation passed, new skin pending |
| Launcher | Unity diagnostic panel only | Home registration, GS37 custom UI skin, shared rotary menu and native six-phase hero |

See [root README](../README.md) for detailed sensor semantics and Unity APIs. Build and test the native APK on the actual watch before enabling the default Home role. Android 8.1 vendor firmware may intercept physical buttons, have a restricted Home picker, or prevent changing the launcher. The system's lock screen and system navigation are not replaced.

## Development milestones

- 0.1.0: Launcher feasibility and input/sensor discovery.
- 0.1.1: Context-aware standard Back/drawer action and standard rotary scrolling.
- 0.1.2: Experimental screenshot blocking (superseded).
- 0.1.3: Restore native screenshot access; leave long Back/F9 to Android.
- 0.1.4: Foreground accelerometer step estimate, Activity screen, synthetic regression checks and home session count.
- 0.1.5: User-started foreground service and partial wake lock for screen-off tracking; no algorithm retuning.
- Next: Native health sensor live streams, saved hero progression, population of an original hero asset library.
- 0.1.6: Automatic local-date daily steps; manually selected workouts, screen-off service, optional CSV and synthetic regression tests. Device calibration/battery tests pending.

- 0.1.7: DIM086 original six-phase prototype, per-DIM encrypted offline save, small pack-specific assets and GitHub prerelease publishing.

- 0.1.8: Own pack ID gs001, new independent encrypted save namespace, adaptive Home, shared rotary Apps/Settings/workout selection; no changes to the step or exercise engine.

- 0.1.9: User-supplied GS37 Home/Drawer/Settings skin, BIGMACCA font, textured rotary ring and fixed gold logo; removed on-screen Apps button. Pack ID, encrypted save, hero progression and activity algorithms unchanged.

- 0.1.10: Shared Drawer/Settings/Workout digital background, 26% smaller selected-name text, supplied Home ring rotating at 6°/s with visibility-aware rendering. Removed obsolete static backgrounds.

- 0.1.11: Replaced BIGMACCA with Airstrike Regular; preserved existing layout, ring speed, navigation, hero pack and save. Old font removed from active APK assets.

- 0.1.12: Three independently rotating Home ring layers (+6, -8, +4°/s); static fit-center Red/Gold/Blue selectable backgrounds with saved UI preference. No changes to the drawer's ring, pack or save.

- 0.1.13: Home ring and hero zone share the static background's geometric center. Clock moves to upper left, battery/date to upper right, hero name to lower left, steps to lower right. Centered pack/phase and horizontal energy fill bar (current energy / next milestone; full at final phase). Progression, save and navigation unchanged. Physical GS37 display verification pending.

## Activity skin, GPS and workout history (0.1.14)

Activity uses six supplied cover/crop backgrounds with preserved aspect ratio: Walking (black), Running (blue), Punching (red), Sit-up (gold), Squat (green), Push-up (purple). Activity, Workout history and GPS diagnostic use physical Back, with no on-screen Back button. The workout mode rotary selector and Settings background remain unchanged; behind the Home fit-centered static background, exposed margins now use solid black.

- Hardware > GPS diagnostic: manually Start/Stop the GPS test; shows GPS provider availability, accuracy, satellite count (if firmware supplies it), raw/filtered speed, fix age, accepted samples and GPS distance. Leaving or pausing the standalone diagnostic stops its GPS subscription.
- Running: requests precise location only on explicit Start or diagnostic Start; tap Start again after granting. On permission refusal, a subsequent Start can still count steps. GPS uses Android GPS_PROVIDER at a requested 1 s interval, rejecting invalid/stale fixes, fixes worse than 15 m and implausible jumps. GPS speed is averaged over recent 10 s; position-based speed is used only when valid GPS displacement is available. No step-length distance fallback. Distance excludes gaps greater than 20 s. Current speed and pace are N/A when unavailable; average pace uses total manually timed session duration (includes pauses and time waiting for first fix), so incomplete GPS produces incomplete distance. Test real accuracy, update rate and battery on GS37 before relying on results.
- Running GPS is owned by the existing foreground tracking service; Android 10+ promotes location service type only on visible manual Start. Location subscription stops on workout Stop, notification Stop or service shutdown. Daily steps still run without requesting GPS at boot. No background-location permission or INTERNET permission is introduced.
- Workout history: private newest-first history of up to 100 manually stopped/orderedly interrupted sessions across all modes. Saves date, duration, count, interruption marker and GPS distance if available; running shows derived average pace and speed. No coordinates stored. Abrupt process death may lose unfinished workouts. No migration of earlier workout records (previously process-local). Pack and encrypted evolution save remain independent.
- Future phone companion: optional first-party app for user-authorized pairing and workout summary synchronization. Not included in this release; no MiwiTracker cloud or third-party API integration.

## Evolution, portrait and Bluetooth QR link (0.1.16)

| Phase | Character | Energy to next phase |
|---|---|---:|
| 1 | Yolkmon | 500 |
| 2 | Fluffymon | 1000 |
| 3 | Pteromon | 2000 |
| 4 | Galemon | 3500 |
| 5 | GrandGalemon | 5000 |
| 6 | Zephagamon | MAX |

- GS001 encrypted save keeps the same path, key alias and pack authentication. Legacy cumulative saves are read as their old phase plus progress above the old phase threshold. The new encrypted format records phase, phase energy and pending portrait mask; already unlocked phases are not revoked and migration does not trigger sound. The 0.1.16 rebalance retains each existing 0.1.15 save's absolute phase Energy and pending portraits without conversion or replay. The target/fill percentage changes for phases 1–4; phase 5 remains 5,000. The save format and DIM ID are unchanged. After writing the new save, older APK versions cannot read it; do not downgrade or uninstall.
- Atlas order: Idle 1/2, Walk 1/2; Run 1/2, Training 1/2; Happy, Sleep, Attack 1/2. Chromakey removes supplied green/magenta backgrounds. Baby I/II have only Idle 1/2, Walk 1, Happy and Sleep; missing animations reuse supplied frames, not recreated art. Idle/walk/run/training respond to confirmed walking or manual workout mode; tapping hero plays Happy. Sleep and Attack frames are reserved for future state and combat logic. Fluffymon was supplied as lossy WebP, so chromakey edges may be imperfect.
- Each actual evolution plays the supplied RECOVERY.ogg once from service-owned progression. No display wake or sound on loading saves. When Home is visible, unlocked and focused, a pending evolution portrait fills width and pans from top to bottom over 3 seconds; when the screen is off, only audio plays (subject to Android media volume). Pending phases are queued in order in the encrypted save; short Back skips the current portrait. If interrupted, it restarts when Home is visible. No portrait for phase 1 was supplied or needed for normal evolution.
- Settings > Battle: Show QR requests temporary Classic Bluetooth discoverability, publishes an ephemeral UUID/token and opens a secure RFCOMM listener. Read QR requests camera/nearby permissions, decodes the invitation, searches for matching Host name, and lets the player select it. Android may prompt for pairing. Both devices verify the session token, exchange pack/phase and Ready messages. No remote save data, stats, combat rules or rewards yet. Back closes the connection. QR is local; no Internet permission. Hardware > Bluetooth diagnostic checks exposed adapter/features and attempts RFCOMM listener creation. Camera, discovery, pairing, actual two-watch links and screen-off audio must be tested on GS37.
