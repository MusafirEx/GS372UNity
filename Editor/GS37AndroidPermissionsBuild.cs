#if UNITY_ANDROID
using System.IO;
using System.Xml;
using UnityEditor.Android;
using UnityEditor.Build;

namespace MusafirEx.GS37.Editor
{
    // Adds optional sensor permissions to the generated Unity library manifest, not source files.
    public sealed class GS37AndroidPermissionsBuild : IPostGenerateGradleAndroidProject
    {
        const string AndroidNamespace = "http://schemas.android.com/apk/res/android";
        public int callbackOrder => 100;

        public void OnPostGenerateGradleAndroidProject(string path)
        {
            string manifest = Path.Combine(path, "src", "main", "AndroidManifest.xml");
            if (!File.Exists(manifest))
                manifest = Path.Combine(path, "unityLibrary", "src", "main", "AndroidManifest.xml");
            if (!File.Exists(manifest))
                throw new BuildFailedException("GS37: Unity-library AndroidManifest.xml was not found.");

            var doc = new XmlDocument { PreserveWhitespace = true };
            doc.Load(manifest);
            var root = doc.DocumentElement;
            if (root == null || root.LocalName != "manifest")
                throw new BuildFailedException("GS37: Invalid generated Android manifest.");

            bool changed = AddPermission(doc, root, GS37Permissions.BodySensors);
            changed |= AddPermission(doc, root, GS37Permissions.ActivityRecognition);
            changed |= AddPermission(doc, root, GS37Permissions.ReadHeartRate);
            if (changed) doc.Save(manifest);
        }

        static bool AddPermission(XmlDocument doc, XmlElement root, string permission)
        {
            foreach (XmlNode node in root.ChildNodes)
                if (node is XmlElement element && element.LocalName == "uses-permission"
                    && element.GetAttribute("name", AndroidNamespace) == permission) return false;

            var item = doc.CreateElement("uses-permission");
            var name = doc.CreateAttribute("android", "name", AndroidNamespace);
            name.Value = permission;
            item.Attributes.Append(name);
            var application = root.SelectSingleNode("application");
            if (application != null) root.InsertBefore(item, application);
            else root.AppendChild(item);
            return true;
        }
    }
}
#endif
