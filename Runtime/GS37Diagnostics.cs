using System;
using System.IO;
using UnityEngine;

namespace MusafirEx.GS37
{
    [Serializable]
    public sealed class GS37DiagnosticReport
    {
        public string schemaVersion = "1";
        public string capturedUtc;
        public GS37DeviceInfo device;
        public GS37SensorInfo[] sensors;
        public GS37SensorData[] latestSamples;
        public string lastError;
    }

    public static class GS37Diagnostics
    {
        public static GS37DiagnosticReport Capture(GS37SensorManager manager, bool includeSamples = false)
        {
            var infos = new GS37SensorInfo[manager == null ? 0 : manager.Sensors.Count];
            if (manager != null)
                for (int i = 0; i < infos.Length; i++) infos[i] = manager.Sensors[i];

            return new GS37DiagnosticReport
            {
                capturedUtc = DateTime.UtcNow.ToString("o"),
                device = GS37Device.Read(),
                sensors = infos,
                latestSamples = includeSamples && manager != null
                    ? manager.GetLatestSamples() : new GS37SensorData[0],
                lastError = manager == null ? "Sensor manager not supplied." : manager.LastError
            };
        }

        public static string ToJson(GS37DiagnosticReport report) => JsonUtility.ToJson(report, true);

        public static string Save(GS37DiagnosticReport report)
        {
            string dir = Path.Combine(Application.persistentDataPath, "GS37");
            Directory.CreateDirectory(dir);
            string file = Path.Combine(dir, "GS37_" + DateTime.UtcNow.ToString("yyyyMMdd_HHmmss_fff") + ".json");
            File.WriteAllText(file, ToJson(report));
            return file;
        }

        // Explicitly share text through Android's chooser; no automatic upload or network traffic.
        public static bool ShareText(GS37DiagnosticReport report)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = player.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var intent = new AndroidJavaObject("android.content.Intent", "android.intent.action.SEND"))
                using (var intentClass = new AndroidJavaClass("android.content.Intent"))
                {
                    using (var ignoredType = intent.Call<AndroidJavaObject>("setType", "text/plain")) { }
                    using (var ignoredExtra = intent.Call<AndroidJavaObject>("putExtra",
                        "android.intent.extra.TEXT", ToJson(report))) { }
                    using (var chooser = intentClass.CallStatic<AndroidJavaObject>("createChooser", intent, "Share GS37 report"))
                        activity.Call("startActivity", chooser);
                }
                return true;
            }
            catch (Exception) { return false; }
#else
            return false;
#endif
        }
    }
}
