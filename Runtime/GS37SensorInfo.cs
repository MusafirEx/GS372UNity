using System;

namespace MusafirEx.GS37
{
    public static class GS37SensorType
    {
        public const int Accelerometer = 1, MagneticField = 2, Gyroscope = 4,
            Light = 5, Pressure = 6, Proximity = 8, Gravity = 9, LinearAcceleration = 10,
            RotationVector = 11, RelativeHumidity = 12, AmbientTemperature = 13,
            GameRotationVector = 15, StepDetector = 18, StepCounter = 19,
            HeartRate = 21, HeartBeat = 31, OffBodyDetection = 34;

        // Observed on the GS37 test unit. These are device-private, not Android-standard types.
        public const int DevicePrivateBase = 65536;
        public const int VendorSpO2 = 65596, VendorVP = 65598, VendorHeartRate = 65599;
        public static bool IsVendorHealth(int type) => type == VendorHeartRate || type == VendorSpO2 || type == VendorVP;
    }

    [Serializable]
    public sealed class GS37SensorInfo
    {
        // Session-local index. Rescan invalidates old indices.
        public int id;
        public int type;
        public string name, vendor, stringType, requiredPermission;
        public int version, minDelayMicroseconds, maxDelayMicroseconds, reportingMode;
        public float maximumRange, resolution, powerMilliAmps;
        public bool wakeUp, vendorPrivate, vendorHealthCandidate;
        public string firmwarePermission;
        public bool firmwarePermissionKnown, permissionGranted;
        public string lastRegistrationResult = "Not attempted";
        public string lastRegistrationDetail, lastRegistrationUtc, lastStopReason;
        public int lastRequestedDelayUs = -1;
        public bool usedDefaultSensor, receivedSample;
    }

    [Serializable]
    public sealed class GS37SensorData
    {
        public int sensorId, type, accuracy;
        // Android monotonic sensor time (nanoseconds), not wall-clock time.
        public long timestampNanoseconds;
        public float[] values;
        public bool IsUsableHeartRate => type == GS37SensorType.HeartRate
            && accuracy > 0 && values != null && values.Length > 0
            && values[0] > 0 && !float.IsNaN(values[0]) && !float.IsInfinity(values[0]);
    }

    public enum GS37ListenResult
    {
        Started, AlreadyListening, NotAndroid, InvalidSensor, PermissionRequired,
        RegistrationFailed, Paused
    }
}
