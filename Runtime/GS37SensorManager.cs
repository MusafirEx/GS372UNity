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
        // Keep a bounded, ordered acceleration stream for step estimation at rates above rendering FPS.
        const int AccelerationQueueCapacity = 256;
        readonly Queue<GS37SensorData> pendingAcceleration = new Queue<GS37SensorData>(AccelerationQueueCapacity);
        readonly List<GS37SensorData> frameAcceleration = new List<GS37SensorData>(AccelerationQueueCapacity);
        long accelerationSamplesDropped;
        bool paused;

        public IReadOnlyList<GS37SensorInfo> Sensors => sensors;
        public string LastError { get; private set; }
        public bool IsAvailable => GS37Device.IsAndroidPlayer;
        // At most one latest event per sensor per Unity frame (not a lossless recorder).
        public event Action<GS37SensorData> SampleReceived;
        // Ordered accelerometer events delivered on the main thread. Oldest events are dropped on overflow.
        public event Action<GS37SensorData> AccelerationSampleReceived;
        public long AccelerationSamplesDropped { get { lock (sync) return accelerationSamplesDropped; } }

#if UNITY_ANDROID && !UNITY_EDITOR
        AndroidJavaObject manager;
        readonly List<AndroidJavaObject> handles = new List<AndroidJavaObject>();
        readonly Dictionary<int, Listener> listeners = new Dictionary<int, Listener>();
        // An explicit, bounded foreground vendor health test; never collect in the background.
        const float VendorHealthTimeoutSeconds = 45f;
        int activeVendorSensor = -1;
        float vendorDeadline;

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
                        if (!active) return;
                        owner.pending[id] = data;
                        if (type == GS37SensorType.Accelerometer)
                        {
                            if (owner.pendingAcceleration.Count >= AccelerationQueueCapacity)
                            {
                                owner.pendingAcceleration.Dequeue();
                                owner.accelerationSamplesDropped++;
                            }
                            owner.pendingAcceleration.Enqueue(data);
                        }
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
                            info.vendorPrivate = info.type >= GS37SensorType.DevicePrivateBase;
                            info.vendorHealthCandidate = GS37SensorType.IsVendorHealth(info.type);
                            // On Android 8.1 this metadata accessor exists (non-public API).
                            // It is best-effort only: no hidden-API exemption or permission bypass.
                            if (info.vendorPrivate && GS37Device.ApiLevel <= 27)
                            {
                                try
                                {
                                    info.firmwarePermission = sensor.Call<string>("getRequiredPermission");
                                    info.firmwarePermissionKnown = true;
                                }
                                catch (Exception) { }
                            }
                            info.requiredPermission = GS37Permissions.RequiredFor(info);
                            info.permissionGranted = GS37Permissions.Has(info.requiredPermission);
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
            info.lastRegistrationUtc = DateTime.UtcNow.ToString("o");
            info.lastRegistrationDetail = null;
            info.lastRequestedDelayUs = -1;
            info.lastStopReason = null;
            info.usedDefaultSensor = false;
            info.receivedSample = false;
            info.permissionGranted = GS37Permissions.Has(GS37Permissions.RequiredFor(info));
            if (!info.permissionGranted)
            {
                LastError = "Permission not granted: " + GS37Permissions.RequiredFor(info);
                info.lastRegistrationResult = GS37ListenResult.PermissionRequired.ToString();
                info.lastRegistrationDetail = LastError;
                return GS37ListenResult.PermissionRequired;
            }
            if (info.reportingMode == 2)
            {
                LastError = "One-shot trigger sensor requires requestTriggerSensor; listener not attempted.";
                info.lastRegistrationResult = GS37ListenResult.RegistrationFailed.ToString();
                info.lastRegistrationDetail = LastError;
                return GS37ListenResult.RegistrationFailed;
            }

            bool vendorHealth = GS37SensorType.IsVendorHealth(info.type);
            // The observed GS37 private sensor family uses one foreground measurement at a time.
            if (vendorHealth && activeVendorSensor >= 0)
            {
                int previousId = activeVendorSensor;
                StopListening(previousId);
                sensors[previousId].lastStopReason = "Switched to another vendor health sensor.";
            }

            var listener = new Listener(this, info);
            AndroidJavaObject defaultSensor = null;
            try
            {
                var sensorHandle = handles[id];
                int period;
                if (vendorHealth)
                {
                    // SensorManager.SENSOR_DELAY_FASTEST = 0. Do not clamp this special constant
                    // to the generic microsecond interval used for motion sensors.
                    period = 0;
                    // Use the platform default when the requested type is unique; otherwise
                    // keep the selected handle rather than silently selecting another sensor.
                    int matches = 0;
                    for (int i = 0; i < sensors.Count; i++)
                        if (sensors[i].type == info.type) matches++;
                    if (matches == 1)
                    {
                        try { defaultSensor = manager.Call<AndroidJavaObject>("getDefaultSensor", info.type); }
                        catch (Exception) { }
                        if (defaultSensor != null)
                        {
                            sensorHandle = defaultSensor;
                            info.usedDefaultSensor = true;
                        }
                    }
                }
                else
                {
                    period = Math.Max(10000, samplingPeriodMicroseconds);
                    if (info.minDelayMicroseconds > 0)
                        period = Math.Max(period, info.minDelayMicroseconds);
                }

                info.lastRequestedDelayUs = period;
                if (manager.Call<bool>("registerListener", listener, sensorHandle, period))
                {
                    listeners[id] = listener;
                    latest.Remove(id);
                    if (vendorHealth)
                    {
                        activeVendorSensor = id;
                        vendorDeadline = Time.realtimeSinceStartup + VendorHealthTimeoutSeconds;
                    }
                    info.lastRegistrationResult = GS37ListenResult.Started.ToString();
                    info.lastRegistrationDetail = "Android accepted registerListener; waiting for events.";
                    return GS37ListenResult.Started;
                }

                LastError = "registerListener returned false (type " + info.type
                    + ", delay " + period + ", mode " + info.reportingMode + ").";
            }
            catch (Exception e)
            {
                LastError = e.GetType().Name + ": " + e.Message;
            }
            finally
            {
                if (defaultSensor != null) defaultSensor.Dispose();
            }
            lock (sync)
            {
                listener.active = false;
                pending.Remove(id);
                RemovePendingAccelerationLocked(id);
            }
            try { manager.Call("unregisterListener", listener); } catch (Exception) { }
            info.lastRegistrationResult = GS37ListenResult.RegistrationFailed.ToString();
            info.lastRegistrationDetail = LastError;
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
                RemovePendingAccelerationLocked(id);
            }
            listeners.Remove(id);
            if (activeVendorSensor == id) activeVendorSensor = -1;
            if (id >= 0 && id < sensors.Count) sensors[id].lastStopReason = "Stopped manually or on pause/disable.";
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

        // Caller holds sync. Preserve the ordering of other accelerometers, if present.
        void RemovePendingAccelerationLocked(int id)
        {
            int count = pendingAcceleration.Count;
            for (int i = 0; i < count; i++)
            {
                var data = pendingAcceleration.Dequeue();
                if (data.sensorId != id) pendingAcceleration.Enqueue(data);
            }
        }

        readonly List<GS37SensorData> frameSamples = new List<GS37SensorData>();

        void Update()
        {
            frameSamples.Clear();
            frameAcceleration.Clear();
            lock (sync)
            {
                foreach (var data in pending.Values) frameSamples.Add(data);
                pending.Clear();
                while (pendingAcceleration.Count != 0)
                    frameAcceleration.Add(pendingAcceleration.Dequeue());
            }
            foreach (var data in frameAcceleration)
            {
                if (IsListening(data.sensorId)) AccelerationSampleReceived?.Invoke(data);
            }
            foreach (var data in frameSamples)
            {
                if (!IsListening(data.sensorId)) continue;
                latest[data.sensorId] = data;
                if (data.sensorId >= 0 && data.sensorId < sensors.Count) sensors[data.sensorId].receivedSample = true;
                SampleReceived?.Invoke(data);
            }
#if UNITY_ANDROID && !UNITY_EDITOR
            if (activeVendorSensor >= 0 && Time.realtimeSinceStartup >= vendorDeadline)
            {
                int id = activeVendorSensor;
                StopListening(id);
                sensors[id].lastStopReason = "Vendor health test ended after 45 seconds.";
            }
#endif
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
            lock (sync)
            {
                pending.Clear();
                pendingAcceleration.Clear();
            }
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
