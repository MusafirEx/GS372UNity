using System;
using System.Globalization;
using UnityEngine;

namespace MusafirEx.GS37
{
    [RequireComponent(typeof(GS37SensorManager))]
    [DisallowMultipleComponent]
    [AddComponentMenu("GS37/Hardware Diagnostic Panel")]
    public sealed class GS37DiagnosticPanel : MonoBehaviour
    {
        GS37SensorManager manager;
        GS37DeviceInfo device;
        GUIStyle label, detail, title, button;
        string status = "Ready", savedPath = "";
        int page, selected;
        bool includeSamples;
        Vector2 scroll;

        void Start()
        {
            manager = GetComponent<GS37SensorManager>();
            Application.targetFrameRate = 30;
            Refresh();
        }

        void Refresh()
        {
            device = GS37Device.Read();
            selected = 0;
            status = manager.Scan() ? "Scan complete: " + manager.Sensors.Count + " sensor(s)" : manager.LastError;
        }

        void InitStyles()
        {
            if (label != null) return;
            label = new GUIStyle(GUI.skin.label) { fontSize = 15, wordWrap = true };
            detail = new GUIStyle(label) { fontSize = 13 };
            title = new GUIStyle(label) { fontSize = 21, fontStyle = FontStyle.Bold };
            button = new GUIStyle(GUI.skin.button) { fontSize = 15, wordWrap = true };
        }

        void OnGUI()
        {
            if (manager == null) return;
            InitStyles();
            // Keep controls usable on the 240x282 advertised GS37 panel.
            float scale = Mathf.Min(Screen.width / 360f, Screen.height / 423f);
            if (scale <= 0) return;
            float x = (Screen.width - 360 * scale) * 0.5f;
            float y = (Screen.height - 423 * scale) * 0.5f;
            var oldMatrix = GUI.matrix;
            GUI.matrix = Matrix4x4.TRS(new Vector3(x, y, 0), Quaternion.identity, new Vector3(scale, scale, 1));
            GUILayout.BeginArea(new Rect(8, 6, 344, 411), GUI.skin.box);
            GUILayout.Label("GS37 Diagnostics", title);
            GUILayout.BeginHorizontal();
            Nav("Device", 0); Nav("Sensors", 1); Nav("Report", 2);
            GUILayout.EndHorizontal();

            scroll = GUILayout.BeginScrollView(scroll, GUILayout.Height(311));
            if (page == 0) DrawDevice();
            else if (page == 1) DrawSensors();
            else DrawReport();
            GUILayout.EndScrollView();
            GUILayout.Label(status ?? "", detail, GUILayout.Height(39));
            GUILayout.EndArea();
            GUI.matrix = oldMatrix;
        }

        void Nav(string text, int target)
        {
            if (GUILayout.Button(text, button, GUILayout.Height(36)))
            {
                page = target;
                scroll = Vector2.zero;
            }
        }

        void DrawDevice()
        {
            GUILayout.Label(device.model ?? "Unknown model", label);
            GUILayout.Label("Android: " + (device.androidPlayer ? device.androidRelease + " / API " + device.apiLevel : "Not Android player"), detail);
            GUILayout.Label("Board: " + device.board + " | " + device.hardware, detail);
            GUILayout.Label("CPU: " + device.processor + " (" + device.processorCount + " cores)", detail);
            GUILayout.Label("ABI: " + device.supportedAbis, detail);
            GUILayout.Label("RAM: " + device.memoryMB + " MB", detail);
            GUILayout.Label("GPU: " + device.graphicsDevice, detail);
            GUILayout.Label("Screen: " + device.width + " x " + device.height + " | " + device.dpi.ToString("F0") + " dpi", detail);
            GUILayout.Label("Build: " + device.buildDisplay, detail);
            float level = GS37Battery.Level;
            GUILayout.Label("Battery: " + (level < 0 ? "Unknown" : (level * 100).ToString("F0") + "%") + " / " + GS37Battery.Status, detail);
            if (GUILayout.Button("Refresh device", button, GUILayout.Height(36))) device = GS37Device.Read();
            if (GUILayout.Button("Open Developer Options", button, GUILayout.Height(36)))
                status = GS37Device.OpenDeveloperSettings() ? "Settings intent launched." : "Settings unavailable or blocked.";
        }

        void DrawSensors()
        {
            GUILayout.BeginHorizontal();
            if (GUILayout.Button("Scan / rescan", button, GUILayout.Height(36))) Refresh();
            if (GUILayout.Button("Stop all", button, GUILayout.Height(36))) { manager.StopAll(); status = "Stopped."; }
            GUILayout.EndHorizontal();

            int count = manager.Sensors.Count;
            if (count == 0)
            {
                GUILayout.Label("No accessible sensors.", label);
                GUILayout.Label(manager.LastError ?? "The firmware returned an empty list.", detail);
                return;
            }

            selected = Mathf.Clamp(selected, 0, count - 1);
            GUILayout.BeginHorizontal();
            if (GUILayout.Button("Prev", button, GUILayout.Height(34))) selected = (selected + count - 1) % count;
            GUILayout.Label((selected + 1) + " / " + count, label, GUILayout.Width(74));
            if (GUILayout.Button("Next", button, GUILayout.Height(34))) selected = (selected + 1) % count;
            GUILayout.EndHorizontal();

            var sensor = manager.Sensors[selected];
            GUILayout.Label(sensor.name + "  [" + sensor.type + "]", title);
            GUILayout.Label(sensor.vendor + " | " + sensor.stringType, detail);
            GUILayout.Label("Range: " + sensor.maximumRange + " | Res: " + sensor.resolution + " | " + sensor.powerMilliAmps + " mA", detail);
            GUILayout.Label("Mode: " + sensor.reportingMode + " | Min delay: " + sensor.minDelayMicroseconds + " us", detail);
            string permission = GS37Permissions.RequiredFor(sensor);

            if (!GS37Permissions.Has(permission))
            {
                GUILayout.Label("Permission required: " + permission, detail);
                if (GUILayout.Button("Request permission", button, GUILayout.Height(40)))
                {
                    GS37Permissions.Request(permission);
                    status = "Allow permission, then tap Start.";
                }
            }
            else if (manager.IsListening(sensor.id))
            {
                if (GUILayout.Button("Stop", button, GUILayout.Height(40)))
                {
                    manager.StopListening(sensor.id);
                    status = "Stopped. Last sample retained.";
                }
            }
            else if (GUILayout.Button("Start sensor", button, GUILayout.Height(40)))
            {
                var result = manager.StartListening(sensor.id);
                status = result + (string.IsNullOrEmpty(manager.LastError) ? "" : ": " + manager.LastError);
            }

            if (manager.TryGetLatest(sensor.id, out var data))
            {
                var values = Array.ConvertAll(data.values ?? new float[0],
                    v => v.ToString("G5", CultureInfo.InvariantCulture));
                GUILayout.Label((manager.IsListening(sensor.id) ? "Latest: " : "Last (stopped): ") + string.Join(", ", values), label);
                GUILayout.Label("Accuracy: " + data.accuracy + " | t(ns): " + data.timestampNanoseconds, detail);
                if (data.type == GS37SensorType.HeartRate && !data.IsUsableHeartRate)
                    GUILayout.Label("Heart rate sample is unreliable or no contact.", detail);
            }
            else GUILayout.Label(manager.IsListening(sensor.id) ? "Waiting for sensor event..." : "No sample yet.", detail);
        }

        void DrawReport()
        {
            GUILayout.Label("Report includes device build and sensor metadata.", detail);
            includeSamples = GUILayout.Toggle(includeSamples, "Include latest sensor readings (may be sensitive)");
            if (GUILayout.Button("Save JSON", button, GUILayout.Height(40)))
            {
                try
                {
                    savedPath = GS37Diagnostics.Save(GS37Diagnostics.Capture(manager, includeSamples));
                    status = "Saved JSON.";
                }
                catch (Exception e) { status = "Save failed: " + e.Message; }
            }
            if (GUILayout.Button("Copy JSON", button, GUILayout.Height(40)))
            {
                GUIUtility.systemCopyBuffer = GS37Diagnostics.ToJson(GS37Diagnostics.Capture(manager, includeSamples));
                status = "Copied JSON text.";
            }
            if (GUILayout.Button("Share JSON text", button, GUILayout.Height(40)))
                status = GS37Diagnostics.ShareText(GS37Diagnostics.Capture(manager, includeSamples))
                    ? "Share chooser launched." : "Share unavailable. Use Save or Copy.";
            if (!string.IsNullOrEmpty(savedPath)) GUILayout.Label(savedPath, detail);
            GUILayout.Label("No automatic upload. Health readings are not medical measurements.", detail);
        }
    }
}
