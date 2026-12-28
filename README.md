# GS372UNity

A Unity Package Manager (UPM) package for investigating the GS37 / S9 Ultra standalone Android smartwatch. The initial release uses documented Android APIs through Unity JNI and is also usable on other compatible Android devices. It is **not** an official GS37 SDK.

**Version:** 0.1.0-preview.4  
**Unity:** 2022.3 LTS; Android 8.1 (API 27) is the initial target device assumption, not a verified firmware identification.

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
6. Open the application and use **Device**, **Sensors**, and **Report**. Select one sensor with Prev/Next, request permission when needed, and tap Start. Stop when finished.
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
- `TryGetLatest(id, out sample)` and `SampleReceived`: values, accuracy and Android monotonic timestamp.
- `GS37Permissions.RequiredFor(sensor)`, `Has(permission)`, `Request(permission)`: runtime permission handling. After asynchronous approval, call StartListening again.
- `GS37Diagnostics.Capture(manager)`, `ToJson(report)`, `Save(report)`, `ShareText(report)`: explicit diagnostics export.
- `GS37Device.OpenDeveloperSettings()`: attempts the public Settings intent; does not enable developer mode or bypass restrictions.

The build processor declares standard optional BODY_SENSORS, ACTIVITY_RECOGNITION and READ_HEART_RATE permissions in the generated Android library manifest, but requests authorization only when the application explicitly calls Request. Custom protected sensors may need vendor APIs or other permissions.

## GS37 private health sensor experiment

The physical GS37 test identified accelerometer type 1 working, and private types 65599 (HEART_RATE), 65596 (SPO2) and 65598 (VP) visible but initially failing listener registration. The package now requests body-sensor permission for these three observed types, uses the default sensor when unique, and requests Android's FASTEST delay constant (0) instead of the generic 200 ms interval. Only one private health test is active at a time and it stops after 45 seconds or on pause/disable. The report preserves per-sensor registration result, error, delay, permission, stop reason and whether any sample arrived, even when actual sample values are excluded.

The related public [TraX HealthSensor65599 implementation](https://gitlab.com/ailife8881/better-health-tracker/-/blob/master/app/src/main/java/com/ailife/betterhealth/healthSensors/HealthSensor65599.java) uses Android SensorManager for the same IDs with the FASTEST mode. This is a reference for the API usage, not a guarantee of GS37 firmware compatibility.

Raw vendor event arrays are deliberately not converted to BPM, oxygen saturation or pressure yet; event layout varies by firmware. Actual registration and value mapping must be confirmed on the watch. No privileged service, root, security bypass or simulated sensor readings are included.

## Known limits

- No physical GS37 sensor data is bundled or simulated. Hardware presence, accurate firmware version, CPU ABI and heart-rate availability must be confirmed on a real watch.
- SensorManager exposes sensors registered for applications by the firmware. Experimentally attempts raw events for the three observed private health types; decoded SpO2, VP/blood pressure, raw PPG, crown and other proprietary interfaces are not implemented. No sensor inference or medical interpretation is performed.
- Values follow the Android sensor coordinate system and units, not Unity's coordinates. Step counter values are accumulated since reboot while activated. Heart rate values with unreliable/no-contact status are not usable; consumer watch readings are not medical measurements.
- One-shot trigger sensors are discoverable but not subscribable in this release. Continuous/on-change/special-trigger listener registrations are attempted; device support varies.
- Latest-only sample dispatch is bounded by sensor count; readings may be coalesced. Subscriptions stop on pause/disable; resume requires a new StartListening call. No background collection, wake locks or automatic upload.
- Actual Android APK compatibility and JNI callbacks need testing on the target watch. A Unity editor session is not a substitute for physical-device testing.

## Documentation

- [Android SensorManager](https://developer.android.com/reference/android/hardware/SensorManager)
- [Android Sensor API](https://developer.android.com/reference/android/hardware/Sensor)
- [Unity AndroidJavaProxy](https://docs.unity3d.com/2022.3/Documentation/ScriptReference/AndroidJavaProxy.html)
