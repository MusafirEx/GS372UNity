using System;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Scripting;

namespace MusafirEx.GS37
{
    // All public calls are made on Unity's main thread. Android callbacks only copy data.
    [DisallowMultipleComponent]
    public sealed class GS37SensorManager : MonoBehaviour
    {
        readonly List<GS37SensorInfo> sensors = new List<GS37SensorInfo>();
        readonly Dictionary<int, GS37SensorData> latest = new Dictionary<int, GS37SensorData>();
        readonly Dictionary<int, GS37SensorData> pending = new Dictionary<int, GS37SensorData>();
        readonly object sync = new object();
        bool paused;

        public IReadOnlyList<GS37SensorInfo> Sensors => sensors;
        public string LastError { get; private set; }
        public bool IsAvailable => GS37Device.IsAndroidPlayer;
        // At most one latest event per sensor per Unity frame (not a lossless recorder).
        public event Action<GS37SensorData> SampleReceived;

#if UNITY_ANDROID && !UNITY_EDITOR
        AndroidJavaObject manager;
        readonly List<AndroidJavaObject> handles = new List<AndroidJavaObject>();
        readonly Dictionary<int, Listener> listeners = new Dictionary<int, Listener>();

        [Preserve]
        sealed class Listener : AndroidJavaProxy
        {
            readonly GS37SensorManager owner;
            readonly int id, type;
            public bool active; // Access only while holding owner.sync.

            public Listener(GS37SensorManager owner, GS37SensorInfo info)
                : base("android.hardware.SensorEventListener")
            {
                this.owner = owner;
                id = info.id;
                type = info.type;
                active = true;
            }

            [Preserve]
            public void onSensorChanged(AndroidJavaObject sensorEvent)
            {
                try
                {
                    // Android reuses SensorEvent; get a managed copy immediately.
                    var data = new GS37SensorData
                    {
                        sensorId = id,
                        type = type,
                        accuracy = sensorEvent.Get<int>("accuracy"),
                        timestampNanoseconds = sensorEvent.Get<long>("timestamp"),
                        values = sensorEvent.Get<float[]>("values")
                    };
                    lock (owner.sync)
                    {
                        if (active) owner.pending[id] = data;
                    }
                }
                catch (Exception)
                {
                    // Never call the Unity API from Android's callback thread.
                }
            }

            [Preserve]
            public void onAccuracyChanged(AndroidJavaObject sensor, int accuracy) { }
        }
#endif

        public bool Scan()
        {
            Release();
            LastError = null;
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = player.GetStatic<AndroidJavaObject>("currentActivity"))
                    manager = activity.Call<AndroidJavaObject>("getSystemService", "sensor");

                if (manager == null)
                {
                    LastError = "Android sensor service unavailable.";
                    return false;
                }

                using (var list = manager.Call<AndroidJavaObject>("getSensorList", -1))
                {
                    int count = list.Call<int>("size");
                    for (int i = 0; i < count; i++)
                    {
                        var sensor = list.Call<AndroidJavaObject>("get", i);
                        if (sensor == null) continue;
                        try
                        {
                            var info = new GS37SensorInfo
                            {
                                id = sensors.Count,
                                name = sensor.Call<string>("getName"),
                                vendor = sensor.Call<string>("getVendor"),
                                type = sensor.Call<int>("getType"),
                                stringType = sensor.Call<string>("getStringType"),
                                version = sensor.Call<int>("getVersion"),
                                maximumRange = sensor.Call<float>("getMaximumRange"),
                                resolution = sensor.Call<float>("getResolution"),
                                powerMilliAmps = sensor.Call<float>("getPower"),
                                minDelayMicroseconds = sensor.Call<int>("getMinDelay"),
                                maxDelayMicroseconds = sensor.Call<int>("getMaxDelay"),
                                reportingMode = sensor.Call<int>("getReportingMode"),
                                wakeUp = sensor.Call<bool>("isWakeUpSensor")
                            };
                            info.requiredPermission = GS37Permissions.RequiredFor(info);
                            sensors.Add(info);
                            handles.Add(sensor);
                        }
                        catch
                        {
                            sensor.Dispose();
                            throw;
                        }
                    }
                }
                return true;
            }
            catch (Exception e)
            {
                Release();
                LastError = e.Message;
                return false;
            }
#else
            LastError = "Sensor access is available only in an Android player.";
            return false;
#endif
        }

        public GS37SensorInfo FindFirst(int type)
        {
            for (int i = 0; i < sensors.Count; i++)
                if (sensors[i].type == type) return sensors[i];
            return null;
        }

        public bool IsListening(int id)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            return listeners.ContainsKey(id);
#else
            return false;
#endif
        }

        public GS37ListenResult StartListening(int id, int samplingPeriodMicroseconds = 200000)
        {
            LastError = null;
#if UNITY_ANDROID && !UNITY_EDITOR
            if (paused || !isActiveAndEnabled) return GS37ListenResult.Paused;
            if (manager == null || id < 0 || id >= sensors.Count)
                return GS37ListenResult.InvalidSensor;
            if (listeners.ContainsKey(id)) return GS37ListenResult.AlreadyListening;
            var info = sensors[id];
            if (!GS37Permissions.Has(GS37Permissions.RequiredFor(info)))
                return GS37ListenResult.PermissionRequired;
            if (info.reportingMode == 2)
            {
                LastError = "One-shot trigger sensors are listed but not supported by this listener.";
                return GS37ListenResult.RegistrationFailed;
            }

            var listener = new Listener(this, info);
            try
            {
                int period = Math.Max(10000, samplingPeriodMicroseconds);
                if (info.minDelayMicroseconds > 0)
                    period = Math.Max(period, info.minDelayMicroseconds);
                if (manager.Call<bool>("registerListener", listener, handles[id], period))
                {
                    listeners[id] = listener;
                    latest.Remove(id);
                    return GS37ListenResult.Started;
                }
                LastError = "Android rejected sensor registration.";
            }
            catch (Exception e)
            {
                LastError = e.Message;
            }
            lock (sync)
            {
                listener.active = false;
                pending.Remove(id);
            }
            try { manager.Call("unregisterListener", listener); } catch (Exception) { }
            return GS37ListenResult.RegistrationFailed;
#else
            return GS37ListenResult.NotAndroid;
#endif
        }

        public bool TryGetLatest(int id, out GS37SensorData data)
        {
            return latest.TryGetValue(id, out data);
        }

        public GS37SensorData[] GetLatestSamples()
        {
            var samples = new GS37SensorData[latest.Count];
            latest.Values.CopyTo(samples, 0);
            Array.Sort(samples, (a, b) => a.sensorId.CompareTo(b.sensorId));
            return samples;
        }

        public void StopListening(int id)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            if (!listeners.TryGetValue(id, out var listener)) return;
            lock (sync)
            {
                listener.active = false;
                pending.Remove(id);
            }
            listeners.Remove(id);
            try { if (manager != null) manager.Call("unregisterListener", listener); }
            catch (Exception e) { LastError = e.Message; }
#endif
        }

        public void StopAll()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            var ids = new List<int>(listeners.Keys);
            foreach (int id in ids) StopListening(id);
#endif
        }

        readonly List<GS37SensorData> frameSamples = new List<GS37SensorData>();

        void Update()
        {
            frameSamples.Clear();
            lock (sync)
            {
                foreach (var data in pending.Values) frameSamples.Add(data);
                pending.Clear();
            }
            foreach (var data in frameSamples)
            {
                if (!IsListening(data.sensorId)) continue;
                latest[data.sensorId] = data;
                SampleReceived?.Invoke(data);
            }
        }

        void OnApplicationPause(bool pause)
        {
            paused = pause;
            if (pause) StopAll(); // Resume explicitly; avoid passive health collection.
        }

        void OnDisable() => StopAll();
        void OnDestroy() => Release();

        void Release()
        {
            StopAll();
            lock (sync) pending.Clear();
            latest.Clear();
            sensors.Clear();
#if UNITY_ANDROID && !UNITY_EDITOR
            foreach (var sensor in handles) sensor.Dispose();
            handles.Clear();
            if (manager != null) manager.Dispose();
            manager = null;
#endif
        }
    }
}
