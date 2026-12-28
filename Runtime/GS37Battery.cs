using UnityEngine;

namespace MusafirEx.GS37
{
    public static class GS37Battery
    {
        // Unity returns -1 if battery level is unavailable.
        public static float Level => SystemInfo.batteryLevel;
        public static BatteryStatus Status => SystemInfo.batteryStatus;
    }
}
