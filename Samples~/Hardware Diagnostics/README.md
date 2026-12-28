# Hardware Diagnostics

The diagnostic panel is already part of the runtime package, so no imported scene or prefab is required.

1. Create or open a scene in a regular Unity Android project.
2. Import **Window > TextMeshPro > Import TMP Essential Resources**, then choose **GameObject > GS37 > Hardware Diagnostic Panel**.
3. Add this scene to Build Settings.
4. Switch to Android. Optionally use **Tools > GS37 > Apply recommended Android settings**.
5. Build a signed APK (Unity can use its debug signing key for local testing).
6. Transfer the APK to the watch using Bluetooth or a download link; install with the watch's file manager. Grant installation permission only to the trusted source if prompted.
7. Use Device, Sensors, and Report tabs. For each sensor, tap Start; grant the permission when requested and tap Start again.
8. Save or share the JSON report manually. Keep Include latest sensor readings off unless you want to share personal sensor data.

The TMP interface is created at runtime (Play Mode or APK), not in the edit-mode hierarchy. The Editor does not emulate the watch's sensor hardware.

The optional GS37SensorExample component demonstrates calling the runtime API. Use it separately from the interactive panel to avoid competing for the same sensor subscription.
