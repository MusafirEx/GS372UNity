using System;
using UnityEngine;

namespace MusafirEx.GS37
{
    [Serializable]
    public sealed class GS37ActivitySummary
    {
        public int steps;
        public long processedSamples, droppedSamples;
        public int sensorType, requestedDelayMicroseconds;
        public float estimatedHz, threshold, magnitude;
        public bool counting;
    }

    /// <summary>
    /// Explicit foreground step tracking for GS37 using the available accelerometer.
    /// Counts are estimates, in-memory for the current application session.
    /// </summary>
    [RequireComponent(typeof(GS37SensorManager))]
    [DisallowMultipleComponent]
    [AddComponentMenu("GS37/Step Counter")]
    public sealed class GS37StepCounter : MonoBehaviour
    {
        public const int RequestedDelayMicroseconds = 40000; // 25 Hz requested.
        readonly GS37StepEstimator estimator = new GS37StepEstimator();
        GS37SensorManager manager;
        GS37SensorInfo sensor;
        long lastDropped, droppedDuringSession;
        bool tracking;

        public int Steps => estimator.Steps;
        public int SensorId => IsCounting ? sensor.id : -1;
        public long ProcessedSamples => estimator.Samples;
        public long DroppedSamples => droppedDuringSession;
        public float EstimatedHz => (float)estimator.EstimatedHz;
        public float Magnitude => (float)estimator.Magnitude;
        public float Threshold
        {
            get => (float)estimator.Threshold;
            set => estimator.Threshold = value;
        }
        public bool IsCounting => tracking && OwnsSensor() && manager.IsListening(sensor.id);
        public event Action<int, int> StepsChanged; // delta, total

        bool OwnsSensor()
        {
            return manager != null && sensor != null && sensor.id >= 0 &&
                sensor.id < manager.Sensors.Count && ReferenceEquals(manager.Sensors[sensor.id], sensor);
        }

        public GS37ListenResult StartCounting()
        {
            if (IsCounting) return GS37ListenResult.AlreadyListening;
            StopCounting();
            if (!isActiveAndEnabled) return GS37ListenResult.Paused;
            manager = GetComponent<GS37SensorManager>();
            if (!manager.IsAvailable) return GS37ListenResult.NotAndroid;
            sensor = manager.FindFirst(GS37SensorType.Accelerometer);
            if (sensor == null) return GS37ListenResult.InvalidSensor;

            // The Activity Start command takes ownership of the existing accelerometer subscription,
            // replacing the slower diagnostic interval if necessary.
            if (manager.IsListening(sensor.id)) manager.StopListening(sensor.id);
            estimator.ResetSignal();
            lastDropped = manager.AccelerationSamplesDropped;
            manager.AccelerationSampleReceived += OnAcceleration;
            var result = manager.StartListening(sensor.id, RequestedDelayMicroseconds);
            tracking = result == GS37ListenResult.Started;
            if (!tracking)
            {
                manager.AccelerationSampleReceived -= OnAcceleration;
                sensor = null;
            }
            return result;
        }

        void OnAcceleration(GS37SensorData sample)
        {
            if (!IsCounting || sample.sensorId != sensor.id) return;
            long dropped = manager.AccelerationSamplesDropped;
            if (dropped != lastDropped)
            {
                if (dropped > lastDropped) droppedDuringSession += dropped - lastDropped;
                lastDropped = dropped;
                estimator.ResetSignal();
            }
            int delta = estimator.Push(sample);
            if (delta > 0) StepsChanged?.Invoke(delta, Steps);
        }

        public void StopCounting()
        {
            bool owned = tracking && OwnsSensor();
            tracking = false;
            if (manager != null)
            {
                manager.AccelerationSampleReceived -= OnAcceleration;
                if (owned && manager.IsListening(sensor.id)) manager.StopListening(sensor.id);
            }
            sensor = null;
        }

        public void ResetCount()
        {
            estimator.Reset();
            droppedDuringSession = 0;
            if (manager != null) lastDropped = manager.AccelerationSamplesDropped;
            StepsChanged?.Invoke(0, 0);
        }

        public GS37ActivitySummary Capture()
        {
            return new GS37ActivitySummary
            {
                steps = Steps, processedSamples = ProcessedSamples, droppedSamples = DroppedSamples,
                sensorType = GS37SensorType.Accelerometer,
                requestedDelayMicroseconds = RequestedDelayMicroseconds,
                estimatedHz = EstimatedHz, threshold = Threshold, magnitude = Magnitude,
                counting = IsCounting
            };
        }

        void Update()
        {
            if (tracking && !IsCounting) StopCounting();
        }

        void OnApplicationPause(bool paused) { if (paused) StopCounting(); }
        void OnDisable() => StopCounting();
    }
}
