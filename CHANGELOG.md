# Changelog

## 0.1.0-preview.6
- Add experimental in-memory foreground step estimation from the observed GS37 accelerometer, with cadence confirmation, filtering and adjustable threshold.
- Request acceleration at 25 Hz and deliver ordered samples through a bounded queue, preserving the existing latest-only event API.
- Add TMP Activity tab with count, sampling diagnostics, sensitivity, start/stop/reset and explicit activity summary copy.
- Stop tracking on pause, disable, rescan or Stop All. Add optional synthetic step-estimator tests; physical step-count calibration is still required.

## 0.1.0-preview.5
- Add GS37Health decoder and measurement helpers for the observed hrs3300 heart rate, SpO2 and VP event layout, plus standard Android heart rate.
- Distinguish missing/invalid, contact, accuracy and available states; never use placeholder zero as a measurement.
- Show named readings and unchanged raw values together in the TMP diagnostic panel.
- Document successful physical-device registration and observed indices; VP units and clinical accuracy remain unverified.
- Preserve the native timestamps and existing JSON schema, reporting and listener lifecycle.
- Add optional Edit Mode decoder tests with synthetic fixtures.

## 0.1.0-preview.4
- Recognize observed GS37 private sensor types 65599, 65596, and 65598; preserve native IDs and raw event arrays.
- Try the platform default sensor and FASTEST delay mode for these types, with body sensor permission, one private health measurement at a time and a 45-second foreground timeout.
- Record per-sensor registration and permission diagnostics in JSON and show full details on the sensor panel.
- Experimental; requires physical GS37 testing. No medical-value decoding or privilege escalation.

## 0.1.0-preview.3
- Include Unity asset metadata for package.json, README.md and CHANGELOG.md to prevent immutable package import errors.
- Include metadata for the sample README.

## 0.1.0-preview.2
- Replace legacy IMGUI diagnostics with a dynamically generated uGUI Canvas using TextMeshProUGUI for all text and labels.
- High-contrast typography, larger live sensor values, touch buttons, persistent navigation and scrollable pages, with reference scaling for small watch displays.
- Declare TMP 3.0.7 and uGUI 1.0.0 dependencies and guide users through TMP Essential Resources import.
- Preserve device/sensor/report functionality, JSON export and the existing component script GUID.

## 0.1.0-preview.1
- Initial Unity 2022.3 Android UPM package.
- Enumerate Android SensorManager sensors, including vendor-provided types visible to Android apps.
- Subscribe by session-local sensor index and receive latest values on the Unity thread.
- Device/build, ABI, display and battery information; permission guidance and optional Android build manifest integration.
- Touch-friendly hardware diagnostics, local JSON report, clipboard and Android share chooser.
- No USB, ADB, root, firmware flashing, proprietary sensor driver or simulated readings.
