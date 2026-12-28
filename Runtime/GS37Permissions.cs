using UnityEngine;

namespace MusafirEx.GS37
{
    public static class GS37Permissions
    {
        public const string BodySensors = "android.permission.BODY_SENSORS";
        public const string ActivityRecognition = "android.permission.ACTIVITY_RECOGNITION";
        public const string ReadHeartRate = "android.permission.health.READ_HEART_RATE";

        public static string RequiredFor(GS37SensorInfo sensor)
        {
            if (sensor == null) return null;
            int api = GS37Device.ApiLevel;
            if (!string.IsNullOrEmpty(sensor.firmwarePermission)) return sensor.firmwarePermission;
            // Explicit authorization for the observed GS37 private health types on its Android 8/9 platform.
            if (GS37SensorType.IsVendorHealth(sensor.type)) return BodySensors;
            if (sensor.type == GS37SensorType.HeartRate || sensor.type == GS37SensorType.HeartBeat)
                return api >= 36 ? ReadHeartRate : BodySensors;
            if ((sensor.type == GS37SensorType.StepCounter || sensor.type == GS37SensorType.StepDetector) && api >= 29)
                return ActivityRecognition;
            return string.IsNullOrEmpty(sensor.requiredPermission) ? null : sensor.requiredPermission;
        }

        public static bool Has(string permission)
        {
            if (string.IsNullOrEmpty(permission)) return true;
#if UNITY_ANDROID && !UNITY_EDITOR
            return UnityEngine.Android.Permission.HasUserAuthorizedPermission(permission);
#else
            return false;
#endif
        }

        // Request is asynchronous; call StartListening again after the user grants permission.
        public static void Request(string permission)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            if (!string.IsNullOrEmpty(permission) && !Has(permission))
                UnityEngine.Android.Permission.RequestUserPermission(permission);
#endif
        }
    }
}
