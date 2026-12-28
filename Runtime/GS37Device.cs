using System;
using UnityEngine;

namespace MusafirEx.GS37
{
    [Serializable]
    public sealed class GS37DeviceInfo
    {
        public string model, manufacturer, brand, device, board, hardware, product;
        public string androidRelease, buildDisplay, buildFingerprint, supportedAbis;
        public string unityVersion, graphicsDevice, processor, operatingSystem, applicationVersion;
        public int apiLevel, processorCount, memoryMB, graphicsMemoryMB, width, height;
        public float dpi, batteryLevel;
        public string batteryStatus;
        public bool androidPlayer;
        public string error;
    }

    public static class GS37Device
    {
        public static bool IsAndroidPlayer
        {
            get
            {
#if UNITY_ANDROID && !UNITY_EDITOR
                return true;
#else
                return false;
#endif
            }
        }

        static int cachedApiLevel;

        public static int ApiLevel
        {
            get
            {
#if UNITY_ANDROID && !UNITY_EDITOR
                if (cachedApiLevel == 0)
                    using (var version = new AndroidJavaClass("android.os.Build$VERSION"))
                        cachedApiLevel = version.GetStatic<int>("SDK_INT");
                return cachedApiLevel;
#else
                return 0;
#endif
            }
        }

        public static GS37DeviceInfo Read()
        {
            var info = new GS37DeviceInfo
            {
                model = SystemInfo.deviceModel, unityVersion = Application.unityVersion,
                graphicsDevice = SystemInfo.graphicsDeviceName, processor = SystemInfo.processorType,
                processorCount = SystemInfo.processorCount, memoryMB = SystemInfo.systemMemorySize,
                graphicsMemoryMB = SystemInfo.graphicsMemorySize, operatingSystem = SystemInfo.operatingSystem,
                width = Screen.width, height = Screen.height, dpi = Screen.dpi,
                batteryLevel = SystemInfo.batteryLevel, batteryStatus = SystemInfo.batteryStatus.ToString(),
                applicationVersion = Application.version, androidPlayer = IsAndroidPlayer
            };
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                using (var b = new AndroidJavaClass("android.os.Build"))
                using (var v = new AndroidJavaClass("android.os.Build$VERSION"))
                {
                    info.model = b.GetStatic<string>("MODEL");
                    info.manufacturer = b.GetStatic<string>("MANUFACTURER");
                    info.brand = b.GetStatic<string>("BRAND");
                    info.device = b.GetStatic<string>("DEVICE");
                    info.board = b.GetStatic<string>("BOARD");
                    info.hardware = b.GetStatic<string>("HARDWARE");
                    info.product = b.GetStatic<string>("PRODUCT");
                    info.buildDisplay = b.GetStatic<string>("DISPLAY");
                    info.buildFingerprint = b.GetStatic<string>("FINGERPRINT");
                    info.supportedAbis = string.Join(", ", b.GetStatic<string[]>("SUPPORTED_ABIS"));
                    info.androidRelease = v.GetStatic<string>("RELEASE");
                    info.apiLevel = v.GetStatic<int>("SDK_INT");
                }
            }
            catch (Exception e) { info.error = e.Message; }
#endif
            return info;
        }

        public static bool OpenDeveloperSettings()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = player.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var intent = new AndroidJavaObject("android.content.Intent",
                    "android.settings.APPLICATION_DEVELOPMENT_SETTINGS"))
                    activity.Call("startActivity", intent);
                return true;
            }
            catch (Exception) { return false; }
#else
            return false;
#endif
        }
    }
}
