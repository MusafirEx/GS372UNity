using UnityEditor;
using UnityEngine;
using UnityEngine.Rendering;

namespace MusafirEx.GS37.Editor
{
    public static class GS37BuildSettings
    {
        [MenuItem("GameObject/GS37/Hardware Diagnostic Panel", false, 10)]
        static void CreatePanel()
        {
            if (Resources.Load("TMP Settings") == null)
            {
                if (EditorUtility.DisplayDialog("GS37 TextMeshPro",
                    "Import TMP Essential Resources before creating the diagnostic panel. After importing, run this menu item again.",
                    "Open TMP Importer", "Cancel"))
                {
                    if (!EditorApplication.ExecuteMenuItem("Window/TextMeshPro/Import TMP Essential Resources"))
                        Debug.LogWarning("Open Window > TextMeshPro > Import TMP Essential Resources manually.");
                }
                return;
            }
            var go = new GameObject("GS37 Diagnostics");
            Undo.RegisterCreatedObjectUndo(go, "Create GS37 Diagnostic Panel");
            Undo.AddComponent<GS37DiagnosticPanel>(go);
            Selection.activeGameObject = go;
        }

#if UNITY_ANDROID
        [MenuItem("Tools/GS37/Apply recommended Android settings")]
        static void Apply()
        {
            if (!EditorUtility.DisplayDialog("GS37 Android settings",
                "Set min API 27, IL2CPP, ARMv7 + ARM64, OpenGLES3 and portrait orientation? Review your target API and other build settings separately.",
                "Apply", "Cancel")) return;
            PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel27;
            PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
            PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARMv7 | AndroidArchitecture.ARM64;
            PlayerSettings.SetUseDefaultGraphicsAPIs(BuildTarget.Android, false);
            PlayerSettings.SetGraphicsAPIs(BuildTarget.Android, new[] { GraphicsDeviceType.OpenGLES3 });
            PlayerSettings.defaultInterfaceOrientation = UIOrientation.Portrait;
            Debug.Log("GS37 recommended Android settings applied. Target API unchanged.");
        }
#endif
    }
}
