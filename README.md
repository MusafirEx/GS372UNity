# GS372UNity

A Unity Package Manager (UPM) package for investigating the GS37 / S9 Ultra standalone Android smartwatch. The initial release uses documented Android APIs through Unity JNI and is also usable on other compatible Android devices. It is **not** an official GS37 SDK.

**Version:** 0.1.0-preview.6  
**Unity:** 2022.3 LTS; Android 8.1 (API 27) has been observed on the tested GS37 unit; other firmware versions may differ.

## Two development targets

This repository contains independent Unity and Native Android implementations:

- **Unity UPM** — repository root, including Runtime, Editor and Samples~. Install as described below.
- **[Native Android / Hero Launcher](NativeAndroid~/README.md)** — a Java/Gradle launcher prototype for the GS37 (native version 0.1.16). The `NativeAndroid~` folder is ignored by Unity's package asset importer.
- **[Native APK build workflow](.github/workflows/native-android.yml)** — GitHub Actions builds a downloadable APK from the native project, without requiring Android Studio on the user's computer.

Hardware findings and sensor mappings are shared references; each implementation has its own release version. The Unity package version is unchanged for this native-only addition.

## Installation

In Unity: **Window > Package Manager > + > Add package from git URL**:

```text
https://github.com/MusafirEx/GS372UNity.git
```

## First APK (without ADB)

1. Install Android Build Support, SDK/NDK and OpenJDK in Unity Hub.
2. Import **Window > TextMeshPro > Import TMP Essential Resources**, then open a scene and select **GameObject > GS37 > Hardware Diagnostic Panel**.
3. Add the scene to Build Settings and switch to Android.
4. Optionally select **Tools > GS37 > Apply recommended Android settings** (min API 27, IL2CPP, ARMv7 + ARM64, OpenGLES3, portrait). The target API is not changed.
5. Build an APK and transfer it by Bluetooth or a trusted download link to the watch. Install using File Manager or the browser; Android may request approval for that installation source.
6. Open the application and use **Device**, **Sensors**, **Activity**, and **Report**. Select one sensor with Prev/Next, request permission when needed, and tap Start. Stop when finished.
7. Save the JSON report under Unity's persistent data directory, copy it, or explicitly share JSON text using the Android chooser. Availability of share targets and file browsing depends on firmware. Reports exclude live readings by default.

No Developer Options, USB, ADB, Internet, root or firmware modification is required for the package itself. The watch must allow installation of third-party APKs.

## TextMeshPro diagnostic UI

The panel generates a touch-friendly uGUI Canvas with TextMeshProUGUI text, high-contrast colors, larger live sensor values and scrollable content. The package declares TextMeshPro 3.0.7 and uGUI 1.0.0 dependencies. Canvas scaling uses a 320 x 376 reference resolution for the 240 x 282 watch display. You can assign a custom SDF font in the panel Inspector; otherwise it uses TMP Essential Resources' default font. Import the essentials in the Unity project before building, including existing scenes created by preview.1. The generated UI appears in Play Mode / on-device, not as an authored edit-mode hierarchy.

## Runtime API

Add a `GS37SensorManager` component and call methods from the Unity main thread:

```csharp
using MusafirEx.GS37;
using UnityEngine;

public class SensorExample : MonoBehaviour
{
    public GS37SensorManager manager;

    void Start()
    {
        manager.SampleReceived += OnSample;
        if (!manager.Scan())
        {
            Debug.LogWarning(manager.LastError);
            return;
        }
        foreach (var sensor in manager.Sensors)
            Debug.Log(sensor.id + ": " + sensor.name + " (" + sensor.type + ")");

        var accel = manager.FindFirst(GS37SensorType.Accelerometer);
        if (accel != null)
            Debug.Log(manager.StartListening(accel.id));
    }

    void OnSample(GS37SensorData sample)
    {
        // Latest per sensor per Unity frame, not a lossless stream.
        Debug.Log(sample.type + ": " + string.Join(", ", sample.values));
    }

    void OnDestroy()
    {
        if (manager != null)
        {
            manager.SampleReceived -= OnSample;
            manager.StopAll();
        }
    }
}
```

- `GS37Device.Read()`: Android build, ABI, CPU/GPU, RAM, display, battery.
- `GS37Battery.Level`: 0..1, or -1 if unavailable.
- `Scan()` / `Sensors` / `FindFirst(type)`: metadata; sensor IDs are session-local list indices (invalidated by rescan).
- `StartListening(id, periodMicroseconds)` / `StopListening(id)` / `StopAll()`: sensor subscription.
- `TryGetLatest(id, out sample)` and `SampleReceived`: values, accuracy and native event timestamp (vendor firmware may use a different clock).
- `GS37Permissions.RequiredFor(sensor)`, `Has(permission)`, `Request(permission)`: runtime permission handling. After asynchronous approval, call StartListening again.
- `GS37Diagnostics.Capture(manager)`, `ToJson(report)`, `Save(report)`, `ShareText(report)`: explicit diagnostics export.
- `GS37Device.OpenDeveloperSettings()`: attempts the public Settings intent; does not enable developer mode or bypass restrictions.

The build processor declares standard optional BODY_SENSORS, ACTIVITY_RECOGNITION and READ_HEART_RATE permissions in the generated Android library manifest, but requests authorization only when the application explicitly calls Request. Custom protected sensors may need vendor APIs or other permissions.

## GS37 private health sensor experiment

The physical GS37 test identified accelerometer type 1 working, and private types 65599 (HEART_RATE), 65596 (SPO2) and 65598 (VP) visible but initially failing listener registration. The package now requests body-sensor permission for these three observed types, uses the default sensor when unique, and requests Android's FASTEST delay constant (0) instead of the generic 200 ms interval. Only one private health test is active at a time and it stops after 45 seconds or on pause/disable. The report preserves per-sensor registration result, error, delay, permission, stop reason and whether any sample arrived, even when actual sample values are excluded.

The related public [TraX HealthSensor65599 implementation](https://gitlab.com/ailife8881/better-health-tracker/-/blob/master/app/src/main/java/com/ailife/betterhealth/healthSensors/HealthSensor65599.java) uses Android SensorManager for the same IDs with the FASTEST mode. This is a reference for the API usage, not a guarantee of GS37 firmware compatibility.

Physical-device follow-up testing confirmed successful listener registration and received events for all three private types, with BODY_SENSORS granted. The observed hrs3300 vendor event layout is:

| Android sensor type | Name | Relevant event indices |
| --- | --- | --- |
| 65599 | HEART_RATE | values[0] validity/contact indicator; values[1] heart rate (bpm) |
| 65596 | SPO2 | values[0] indicator; values[2] oxygen saturation (%) |
| 65598 | VP | values[0] indicator; values[3], values[4] vendor pressure pair (units not independently verified) |

The 16-element raw arrays remain available unchanged. The decoder treats indicator 1 as contact/validity confirmed, 0 as not confirmed, and other indicators as unknown. A missing, non-finite, unreliable or unavailable reading is not represented as a physiological zero. This is an observed firmware-specific layout, not a universal Android sensor contract, and values are not clinically validated. VP is deliberately labelled as a vendor pair rather than a validated blood-pressure measurement.

### Decoded health API (preview.5)

After scanning the manager and granting the required permission:

```csharp
using MusafirEx.GS37;

// Start the selected measurement, one private health sensor at a time.
GS37SensorInfo sensor = GS37Health.FindSensor(manager, GS37HealthMetric.HeartRate);
if (sensor != null)
{
    if (!GS37Permissions.Has(GS37Permissions.RequiredFor(sensor)))
        GS37Permissions.Request(GS37Permissions.RequiredFor(sensor));
    else
        GS37Health.StartMeasurement(manager, GS37HealthMetric.HeartRate);
}

// After permission approval, call StartMeasurement again.
// In a later frame, or in a button-driven polling routine:
if (GS37Health.TryGetLatest(manager, GS37HealthMetric.HeartRate, out var reading))
    heartRateLabel.text = reading.PrimaryValue.ToString("0") + " bpm";
else
    heartRateLabel.text = reading.Status.ToString();

// Or decode a raw event from manager.SampleReceived:
if (GS37Health.TryDecode(sample, out var decoded))
{
    // decoded.Metric, PrimaryValue, SecondaryValue, HasSecondaryValue
}

// When finished:
GS37Health.StopMeasurement(manager, GS37HealthMetric.HeartRate);
```

Use `OxygenSaturation` for SpO2 and `VendorPressure` for VP. Standard Android heart-rate type 21 is also decoded using index 0 without the vendor contact indicator. `Decode(sample)` always returns a status; `TryDecode` and `TryGetLatest` return true only for available decoded values, and retain the status for failures. For live vs last-stopped readings check `manager.IsListening(sensor.id)`; a successful new registration clears the old sample. The same raw event and timestamp are retained in JSON when the user explicitly includes readings. The TMP diagnostic panel shows decoded and raw values together. No privileged service, root, security bypass or simulated runtime sensor readings are included.

## Step counter (preview.6)

The tested GS37 exposes a three-axis accelerometer (type 1) but does not expose a standard step detector or step counter. This package estimates steps from raw acceleration magnitude with a fast/slow filter, hysteresis, minimum candidate interval and cadence confirmation. It is an experimental wrist-based estimate; hand movements, clipped sensor readings, sampling gaps and firmware differences can affect the count. No vendor API is required.

Open **Activity**, tap **Start counting**, then walk a known number of steps. The panel displays the processed sample count, estimated actual sample rate, dropped samples and threshold (lower is more sensitive). **Reset steps** clears the session. **Copy activity JSON** explicitly copies a summary for comparison. No activity values are uploaded or added to the hardware report by default.

The tracker requests 25 Hz (40,000 microseconds), subject to the accelerometer's supported rate and actual firmware delivery. A bounded 256-event acceleration queue prevents frame-rate coalescing from discarding intermediate samples in normal conditions; overflowing the queue drops oldest entries and resets the estimator signal. No guarantee of lossless collection. The normal `SampleReceived` event remains latest-only.

### Unity API

Add a `GS37StepCounter` component next to `GS37SensorManager`, then scan once and explicitly start.

```csharp
var manager = GetComponent<GS37SensorManager>();
var counter = GetComponent<GS37StepCounter>();
if (manager.Scan())
    counter.StartCounting();

// Read counter.Steps in the game UI, or use counter.StepsChanged (delta, total).
// counter.StopCounting();  // stop the accelerometer session
// counter.ResetCount();    // reset only the in-memory session
```

Starting the counter takes ownership of the chosen accelerometer subscription (restarts a pre-existing accelerometer diagnostic listener to request 25 Hz). Stopping the counter stops that subscription. Step tracking remains active while navigating diagnostic tabs, but stops when the app is paused, the component is disabled, sensors are rescanned or Stop All is selected. It does not collect while suspended or retain the count across application restarts. Native step-detector types are not required. A game can persist confirmed step counts separately.

## Decoder and step estimator tests

The optional Edit Mode test assembly uses synthetic events only. To run it, install Unity Test Framework in a development project, add `com.musafirex.gs37` to the `testables` array in `Packages/manifest.json`, and use **Window > General > Test Runner > EditMode**. Tests exercise the observed health indices, status handling, invalid payloads, the standard Android heart-rate layout and synthetic step-estimator signals without requiring an Android device.

## Known limits

- No physical GS37 sensor data is bundled or simulated. Firmware variants, CPU ABI and sensor semantics still need verification on each device.
- SensorManager exposes sensors registered for applications by the firmware. Provides experimental decoded readings for the three observed private health types; raw PPG, crown and other proprietary interfaces are not implemented. VP meaning and units remain unverified. The experimental step estimate is derived from accelerometer signals, with no medical interpretation.
- Values follow the Android sensor coordinate system and units, not Unity's coordinates. Native Android step-counter values are accumulated since reboot while activated; the GS37 acceleration estimator instead counts in-memory session steps. Heart rate values with unreliable/no-contact status are not usable; consumer watch readings are not medical measurements.
- One-shot trigger sensors are discoverable but not subscribable in this release. Continuous/on-change/special-trigger listener registrations are attempted; device support varies.
- Latest-only sample dispatch is bounded by sensor count; readings may be coalesced. Ordered acceleration events are drained separately from a bounded queue. Subscriptions stop on pause/disable; resume requires a new StartListening call. No background collection, wake locks or automatic upload.
- Actual Android APK compatibility and JNI callbacks need testing on the target watch. A Unity editor session is not a substitute for physical-device testing.

## Documentation

- [Android SensorManager](https://developer.android.com/reference/android/hardware/SensorManager)
- [Android Sensor API](https://developer.android.com/reference/android/hardware/Sensor)
- [Unity AndroidJavaProxy](https://docs.unity3d.com/2022.3/Documentation/ScriptReference/AndroidJavaProxy.html)
