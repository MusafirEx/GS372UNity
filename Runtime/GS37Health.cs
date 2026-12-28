using System;

namespace MusafirEx.GS37
{
    public enum GS37HealthMetric { Unknown, HeartRate, OxygenSaturation, VendorPressure }
    public enum GS37HealthStatus
    {
        NoSample, UnsupportedSensor, InvalidPayload, NoContact, UnknownContact,
        Unreliable, WaitingForValue, Available
    }

    /// <summary>
    /// Decoded sensor event, not a medical assessment. The vendor layout is experimental.
    /// Only use PrimaryValue/SecondaryValue when IsAvailable is true.
    /// </summary>
    [Serializable]
    public sealed class GS37HealthReading
    {
        public GS37HealthMetric Metric { get; internal set; }
        public GS37HealthStatus Status { get; internal set; }
        public int SourceType { get; internal set; }
        public int SensorId { get; internal set; } = -1;
        public int Accuracy { get; internal set; }
        public long TimestampNanoseconds { get; internal set; }
        public bool ContactKnown { get; internal set; }
        public bool HasContact { get; internal set; }
        public float PrimaryValue { get; internal set; }
        public float SecondaryValue { get; internal set; }
        public bool HasSecondaryValue { get; internal set; }

        public bool IsAvailable => Status == GS37HealthStatus.Available;
    }

    /// <summary>
    /// GS37 / hrs3300 vendor event decoder and convenience API. Does not request
    /// permissions automatically, change the underlying listener lifecycle or synthesize values.
    /// </summary>
    public static class GS37Health
    {
        public static GS37HealthMetric MetricFor(int type)
        {
            switch (type)
            {
                case GS37SensorType.HeartRate:
                case GS37SensorType.VendorHeartRate: return GS37HealthMetric.HeartRate;
                case GS37SensorType.VendorSpO2: return GS37HealthMetric.OxygenSaturation;
                case GS37SensorType.VendorVP: return GS37HealthMetric.VendorPressure;
                default: return GS37HealthMetric.Unknown;
            }
        }

        static bool Finite(float value) => !float.IsNaN(value) && !float.IsInfinity(value);

        public static GS37HealthReading Decode(GS37SensorData sample)
        {
            var reading = new GS37HealthReading { Status = GS37HealthStatus.NoSample };
            if (sample == null) return reading;
            reading.Metric = MetricFor(sample.type);
            reading.SourceType = sample.type;
            reading.SensorId = sample.sensorId;
            reading.Accuracy = sample.accuracy;
            reading.TimestampNanoseconds = sample.timestampNanoseconds;
            if (reading.Metric == GS37HealthMetric.Unknown)
            {
                reading.Status = GS37HealthStatus.UnsupportedSensor;
                return reading;
            }

            bool vendor = GS37SensorType.IsVendorHealth(sample.type);
            int primary = sample.type == GS37SensorType.VendorHeartRate ? 1 :
                sample.type == GS37SensorType.VendorSpO2 ? 2 :
                sample.type == GS37SensorType.VendorVP ? 3 : 0;
            int secondary = sample.type == GS37SensorType.VendorVP ? 4 : -1;
            var values = sample.values;
            int last = secondary >= 0 ? secondary : primary;
            if (values == null || values.Length <= last)
            {
                reading.Status = GS37HealthStatus.InvalidPayload;
                return reading;
            }

            // On the observed GS37 layout index 0 is a vendor validity/contact indicator,
            // not a physiological value. Other firmware may use a different layout.
            if (vendor)
            {
                if (!Finite(values[0]))
                {
                    reading.Status = GS37HealthStatus.InvalidPayload;
                    return reading;
                }
                reading.ContactKnown = values[0] == 0f || values[0] == 1f;
                reading.HasContact = values[0] == 1f;
                if (!reading.ContactKnown || !reading.HasContact)
                {
                    reading.Status = reading.ContactKnown
                        ? GS37HealthStatus.NoContact : GS37HealthStatus.UnknownContact;
                    return reading;
                }
            }
            if (sample.accuracy <= 0)
            {
                reading.Status = GS37HealthStatus.Unreliable;
                return reading;
            }
            if (!Finite(values[primary]) || (secondary >= 0 && !Finite(values[secondary])))
            {
                reading.Status = GS37HealthStatus.InvalidPayload;
                return reading;
            }
            if (values[primary] <= 0f || (secondary >= 0 && values[secondary] <= 0f))
            {
                reading.Status = GS37HealthStatus.WaitingForValue;
                return reading;
            }

            // No clinical limits or diagnosis. Reject impossible percentage payloads.
            if (reading.Metric == GS37HealthMetric.OxygenSaturation && values[primary] > 100f)
            {
                reading.Status = GS37HealthStatus.InvalidPayload;
                return reading;
            }

            reading.PrimaryValue = values[primary];
            if (secondary >= 0)
            {
                reading.SecondaryValue = values[secondary];
                reading.HasSecondaryValue = true;
            }
            reading.Status = GS37HealthStatus.Available;
            return reading;
        }

        public static bool TryDecode(GS37SensorData sample, out GS37HealthReading reading)
        {
            reading = Decode(sample);
            return reading.IsAvailable;
        }

        /// <summary>Find a sensor after manager.Scan(). Prefer the observed GS37 health types.</summary>
        public static GS37SensorInfo FindSensor(GS37SensorManager manager, GS37HealthMetric metric)
        {
            if (manager == null) return null;
            switch (metric)
            {
                case GS37HealthMetric.HeartRate:
                    return manager.FindFirst(GS37SensorType.VendorHeartRate)
                        ?? manager.FindFirst(GS37SensorType.HeartRate);
                case GS37HealthMetric.OxygenSaturation:
                    return manager.FindFirst(GS37SensorType.VendorSpO2);
                case GS37HealthMetric.VendorPressure:
                    return manager.FindFirst(GS37SensorType.VendorVP);
                default:
                    return null;
            }
        }

        public static GS37ListenResult StartMeasurement(GS37SensorManager manager, GS37HealthMetric metric)
        {
            var sensor = FindSensor(manager, metric);
            return sensor == null ? GS37ListenResult.InvalidSensor : manager.StartListening(sensor.id);
        }

        public static void StopMeasurement(GS37SensorManager manager, GS37HealthMetric metric)
        {
            var sensor = FindSensor(manager, metric);
            if (sensor != null) manager.StopListening(sensor.id);
        }

        /// <summary>
        /// Returns true only for an available decoded value. Stopped sensors may retain
        /// their last sample; check manager.IsListening or start a new measurement for live data.
        /// </summary>
        public static bool TryGetLatest(GS37SensorManager manager, GS37HealthMetric metric,
            out GS37HealthReading reading)
        {
            var sensor = FindSensor(manager, metric);
            if (sensor == null)
            {
                reading = new GS37HealthReading { Metric = metric, Status = GS37HealthStatus.UnsupportedSensor };
                return false;
            }
            if (!manager.TryGetLatest(sensor.id, out var sample))
            {
                reading = new GS37HealthReading
                {
                    Metric = metric, SensorId = sensor.id, SourceType = sensor.type,
                    Status = GS37HealthStatus.NoSample
                };
                return false;
            }
            return TryDecode(sample, out reading);
        }
    }
}
