using System;
using System.Globalization;
using TMPro;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace MusafirEx.GS37
{
    [RequireComponent(typeof(GS37SensorManager))]
    [DisallowMultipleComponent]
    [AddComponentMenu("GS37/Hardware Diagnostic Panel")]
    public sealed class GS37DiagnosticPanel : MonoBehaviour
    {
        [Tooltip("Optional SDF font. Otherwise use the font from TMP Essential Resources.")]
        [SerializeField] TMP_FontAsset fontAsset;

        static readonly Color Background = new Color32(9, 17, 29, 255);
        static readonly Color Surface = new Color32(25, 39, 56, 255);
        static readonly Color Accent = new Color32(15, 102, 174, 255);
        static readonly Color Foreground = new Color32(245, 249, 255, 255);
        static readonly Color Secondary = new Color32(204, 220, 236, 255);

        GS37SensorManager manager;
        GS37StepCounter stepCounter;
        GS37DeviceInfo device;
        GameObject canvasObject, ownedEventSystem;
        readonly RectTransform[] pages = new RectTransform[4];
        readonly ScrollRect[] scrolls = new ScrollRect[4];
        readonly Button[] tabs = new Button[4];
        TMP_Text statusText, deviceTitle, deviceDetails, batteryText;
        TMP_Text sensorIndex, sensorTitle, sensorDetails, permissionText, liveValue, liveDetails;
        TMP_Text actionLabel, includeLabel, pathLabel;
        TMP_Text stepValue, stepDetails, stepActionLabel, thresholdLabel;
        Button stepAction;
        Button previous, next, sensorAction;
        int page, selected;
        bool includeSamples;
        string savedPath = "";
        float nextRefresh;

        void Start()
        {
            manager = GetComponent<GS37SensorManager>();
            stepCounter = GetComponent<GS37StepCounter>();
            if (stepCounter == null) stepCounter = gameObject.AddComponent<GS37StepCounter>();
            Application.targetFrameRate = 30;

            if (fontAsset == null)
            {
                var settings = Resources.Load<TMP_Settings>("TMP Settings");
                if (settings != null) fontAsset = TMP_Settings.defaultFontAsset;
            }
            if (fontAsset == null)
            {
                Debug.LogError("GS37: Import TMP Essential Resources (Window > TextMeshPro) or assign an SDF font asset.", this);
                return;
            }

            CreateUI();
            Refresh();
        }

        void OnEnable()
        {
            if (canvasObject != null) canvasObject.SetActive(true);
        }

        void OnDisable()
        {
            if (stepCounter != null) stepCounter.StopCounting();
            if (manager != null) manager.StopAll();
            if (canvasObject != null) canvasObject.SetActive(false);
        }

        void OnDestroy()
        {
            if (canvasObject != null) Destroy(canvasObject);
            if (ownedEventSystem != null) Destroy(ownedEventSystem);
        }

        void Update()
        {
            if (canvasObject == null || Time.unscaledTime < nextRefresh) return;
            nextRefresh = Time.unscaledTime + 0.2f;
            if (page == 0) UpdateBattery();
            else if (page == 1) UpdateSensor();
            else if (page == 2) UpdateActivity();
        }

        void EnsureEventSystem()
        {
            var events = EventSystem.current;
            if (events == null) events = FindObjectOfType<EventSystem>();
            if (events == null)
            {
                ownedEventSystem = new GameObject("GS37 EventSystem", typeof(EventSystem));
                events = ownedEventSystem.GetComponent<EventSystem>();
            }
            if (events.GetComponent<BaseInputModule>() != null) return;
#if ENABLE_INPUT_SYSTEM && !ENABLE_LEGACY_INPUT_MANAGER
            // Avoid a mandatory Input System dependency; support the module if the project uses it.
            var moduleType = Type.GetType("UnityEngine.InputSystem.UI.InputSystemUIInputModule, Unity.InputSystem");
            if (moduleType != null)
            {
                var module = events.gameObject.AddComponent(moduleType);
                moduleType.GetMethod("AssignDefaultActions", Type.EmptyTypes)?.Invoke(module, null);
            }
            else Debug.LogWarning("GS37: Add an Input System UI Input Module to the EventSystem.");
#else
            events.gameObject.AddComponent<StandaloneInputModule>();
#endif
        }

        void CreateUI()
        {
            EnsureEventSystem();
            canvasObject = new GameObject("GS37 TMP Canvas", typeof(RectTransform), typeof(Canvas),
                typeof(CanvasScaler), typeof(GraphicRaycaster));
            canvasObject.transform.SetParent(transform, false);
            var canvas = canvasObject.GetComponent<Canvas>();
            canvas.renderMode = RenderMode.ScreenSpaceOverlay;
            canvas.sortingOrder = 100;
            var scaler = canvasObject.GetComponent<CanvasScaler>();
            scaler.uiScaleMode = CanvasScaler.ScaleMode.ScaleWithScreenSize;
            scaler.referenceResolution = new Vector2(320, 376);
            scaler.screenMatchMode = CanvasScaler.ScreenMatchMode.MatchWidthOrHeight;
            scaler.matchWidthOrHeight = 0.5f;

            var root = NewRect("Root", canvasObject.transform);
            Stretch(root);
            AddImage(root, Background, true);
            var rootLayout = Vertical(root, 6);
            rootLayout.padding = new RectOffset(9, 9, 7, 7);

            Label(root, "GS37 Diagnostics", 23, true, Foreground, 30);
            var nav = Row(root, "Navigation", 42);
            tabs[0] = MakeButton(nav, "Device", () => ShowPage(0), out var deviceTab, 42);
            tabs[1] = MakeButton(nav, "Sensors", () => ShowPage(1), out var sensorTab, 42);
            tabs[2] = MakeButton(nav, "Activity", () => ShowPage(2), out var activityTab, 42);
            tabs[3] = MakeButton(nav, "Report", () => ShowPage(3), out var reportTab, 42);
            foreach (var tabLabel in new[] { deviceTab, sensorTab, activityTab, reportTab })
            {
                tabLabel.fontSize = 16;
                tabLabel.enableWordWrapping = false;
            }

            var contentHost = NewRect("Page Host", root);
            contentHost.gameObject.AddComponent<LayoutElement>().flexibleHeight = 1;
            for (int i = 0; i < pages.Length; i++)
                pages[i] = MakeScrollPage(contentHost, i, out scrolls[i]);

            statusText = Label(root, "Ready", 16, false, Secondary, 42);
            statusText.overflowMode = TextOverflowModes.Ellipsis;
            statusText.gameObject.GetComponent<LayoutElement>().preferredHeight = 42;

            BuildDevice(pages[0]);
            BuildSensors(pages[1]);
            BuildActivity(pages[2]);
            BuildReport(pages[3]);
            ShowPage(0);
        }

        void BuildDevice(RectTransform content)
        {
            deviceTitle = Label(content, "Device", 25, true, Foreground);
            deviceDetails = Label(content, "", 19, false, Foreground);
            batteryText = Label(content, "", 20, true, Foreground);
            MakeButton(content, "Refresh device", () =>
            {
                device = GS37Device.Read();
                UpdateDevice();
                SetStatus("Device refreshed.");
            }, out _);
            MakeButton(content, "Open Developer Options", () =>
                SetStatus(GS37Device.OpenDeveloperSettings() ? "Settings intent launched." :
                    "Settings unavailable or blocked."), out _);
        }

        void BuildSensors(RectTransform content)
        {
            var tools = Row(content, "Sensor Tools", 44);
            MakeButton(tools, "Rescan", Refresh, out _);
            MakeButton(tools, "Stop all", () =>
            {
                stepCounter.StopCounting();
                manager.StopAll();
                SetStatus("All sensors stopped.");
                UpdateSensor();
            }, out _);

            var selection = Row(content, "Sensor Navigation", 44);
            previous = MakeButton(selection, "Prev", () => Select(-1), out _);
            sensorIndex = Label(selection, "0 / 0", 19, true, Foreground, 44, TextAlignmentOptions.Center);
            var indexLayout = sensorIndex.GetComponent<LayoutElement>();
            indexLayout.preferredWidth = 82;
            indexLayout.flexibleWidth = 1;
            next = MakeButton(selection, "Next", () => Select(1), out _);

            sensorTitle = Label(content, "No sensors", 23, true, Foreground);
            sensorAction = MakeButton(content, "Start sensor", SensorAction, out actionLabel, 48);
            liveValue = Label(content, "No sample yet.", 25, true, Foreground);
            liveDetails = Label(content, "", 17, false, Secondary);
            permissionText = Label(content, "", 17, false, Secondary);
            sensorDetails = Label(content, "", 17, false, Secondary);
        }

        void BuildActivity(RectTransform content)
        {
            Label(content, "Step Counter", 23, true, Foreground);
            stepValue = Label(content, "0 steps", 36, true, Foreground, 48, TextAlignmentOptions.Center);
            stepDetails = Label(content, "", 17, false, Secondary);
            stepAction = MakeButton(content, "Start counting", () =>
            {
                if (stepCounter.IsCounting)
                {
                    stepCounter.StopCounting();
                    SetStatus("Step tracking stopped.");
                }
                else
                {
                    var result = stepCounter.StartCounting();
                    SetStatus(result + (string.IsNullOrEmpty(manager.LastError) ? "" : ": " + manager.LastError));
                }
                UpdateActivity();
            }, out stepActionLabel, 48);
            MakeButton(content, "Reset steps", () =>
            {
                stepCounter.ResetCount();
                SetStatus("Session count reset.");
                UpdateActivity();
            }, out _);

            var sensitivity = Row(content, "Step Sensitivity", 44);
            MakeButton(sensitivity, "-", () =>
            {
                stepCounter.Threshold -= 0.1f;
                UpdateActivity();
            }, out _);
            thresholdLabel = Label(sensitivity, "", 16, true, Foreground, 44, TextAlignmentOptions.Center);
            thresholdLabel.GetComponent<LayoutElement>().preferredWidth = 120;
            MakeButton(sensitivity, "+", () =>
            {
                stepCounter.Threshold += 0.1f;
                UpdateActivity();
            }, out _);
            Label(content, "Threshold (m/s²). Lower = more sensitive. Try a known step count for calibration.", 16, false, Secondary);
            MakeButton(content, "Copy activity JSON", () =>
            {
                GUIUtility.systemCopyBuffer = JsonUtility.ToJson(stepCounter.Capture(), true);
                SetStatus("Copied activity summary.");
            }, out _);
            Label(content, "Estimated steps. Foreground only; pauses when the app is paused. No background tracking.", 17, false, Secondary);
        }

        void UpdateActivity()
        {
            if (stepCounter == null || stepAction == null) return;
            var summary = stepCounter.Capture();
            bool available = manager.FindFirst(GS37SensorType.Accelerometer) != null;
            SetText(stepValue, summary.steps + " steps");
            SetText(stepActionLabel, summary.counting ? "Stop counting" : "Start counting");
            stepAction.interactable = available;
            SetText(thresholdLabel, "Threshold\n" + summary.threshold.ToString("F2", CultureInfo.InvariantCulture));
            SetText(stepDetails, (available ? (summary.counting ? "Tracking" : "Stopped") : "No accelerometer") +
                " | Requested 25 Hz\nActual: " + summary.estimatedHz.ToString("F1", CultureInfo.InvariantCulture) +
                " Hz | Samples: " + summary.processedSamples +
                "\nDropped: " + summary.droppedSamples +
                (summary.counting && summary.processedSamples > 20 && summary.estimatedHz > 0 && summary.estimatedHz < 15
                    ? "\nLow sample rate; step estimates may be unreliable." : ""));
        }

        void BuildReport(RectTransform content)
        {
            Label(content, "Diagnostic report", 23, true, Foreground);
            Label(content, "Device build and sensor metadata. Readings are excluded by default.",
                18, false, Secondary);
            MakeButton(content, "Include readings: OFF", () =>
            {
                includeSamples = !includeSamples;
                SetText(includeLabel, includeSamples ? "Include readings: ON" : "Include readings: OFF");
            }, out includeLabel, 46);
            MakeButton(content, "Save JSON", () =>
            {
                try
                {
                    savedPath = GS37Diagnostics.Save(GS37Diagnostics.Capture(manager, includeSamples));
                    SetText(pathLabel, savedPath);
                    SetStatus("Saved JSON.");
                }
                catch (Exception e) { SetStatus("Save failed: " + e.Message); }
            }, out _);
            MakeButton(content, "Copy JSON", () =>
            {
                GUIUtility.systemCopyBuffer = GS37Diagnostics.ToJson(GS37Diagnostics.Capture(manager, includeSamples));
                SetStatus("Copied JSON text.");
            }, out _);
            MakeButton(content, "Share JSON text", () =>
            {
                SetStatus(GS37Diagnostics.ShareText(GS37Diagnostics.Capture(manager, includeSamples))
                    ? "Share chooser launched." : "Share unavailable. Use Save or Copy.");
            }, out _);

            pathLabel = Label(content, "", 16, false, Secondary);
            Label(content, "No automatic upload. Health readings are not medical measurements.",
                17, false, Secondary);
        }

        void ShowPage(int target)
        {
            page = target;
            for (int i = 0; i < pages.Length; i++)
            {
                // Both the scroll and its content belong to the selected tab.
                scrolls[i].gameObject.SetActive(i == target);
                var image = tabs[i].targetGraphic as Image;
                if (image != null) image.color = i == target ? Accent : Surface;
            }
            if (manager != null)
            {
                if (page == 0 && device != null) UpdateDevice();
                else if (page == 1) UpdateSensor();
                else if (page == 2) UpdateActivity();
            }
        }

        void Refresh()
        {
            device = GS37Device.Read();
            selected = 0;
            if (stepCounter != null) stepCounter.StopCounting();
            bool success = manager.Scan();
            SetStatus(success ? "Found " + manager.Sensors.Count + " sensor(s)." : manager.LastError);
            UpdateDevice();
            UpdateSensor();
            UpdateActivity();
            ResetScroll(1);
        }

        void UpdateDevice()
        {
            if (device == null) return;
            SetText(deviceTitle, device.model ?? "Unknown model");
            SetText(deviceDetails,
                "Android: " + (device.androidPlayer ? device.androidRelease + " / API " + device.apiLevel : "Not Android player") +
                "\nBoard: " + device.board + " | " + device.hardware +
                "\nCPU: " + device.processor + " (" + device.processorCount + " cores)" +
                "\nABI: " + device.supportedAbis +
                "\nRAM: " + device.memoryMB + " MB" +
                "\nGPU: " + device.graphicsDevice +
                "\nScreen: " + device.width + " x " + device.height + " | " + device.dpi.ToString("F0") + " dpi" +
                "\nBuild: " + device.buildDisplay);
            UpdateBattery();
        }

        void UpdateBattery()
        {
            float level = GS37Battery.Level;
            SetText(batteryText, "Battery: " + (level < 0 ? "Unknown" :
                (level * 100).ToString("F0") + "%") + " / " + GS37Battery.Status);
        }

        void Select(int direction)
        {
            int count = manager.Sensors.Count;
            if (count == 0) return;
            selected = (selected + direction + count) % count;
            UpdateSensor();
            ResetScroll(1);
        }

        void SensorAction()
        {
            if (manager.Sensors.Count == 0) return;
            var sensor = manager.Sensors[selected];
            string permission = GS37Permissions.RequiredFor(sensor);
            if (!GS37Permissions.Has(permission))
            {
                GS37Permissions.Request(permission);
                SetStatus("Allow permission, then tap Start.");
            }
            else if (manager.IsListening(sensor.id))
            {
                if (stepCounter.SensorId == sensor.id)
                    stepCounter.StopCounting();
                else manager.StopListening(sensor.id);
                SetStatus("Stopped; last sample retained.");
            }
            else
            {
                var result = manager.StartListening(sensor.id);
                SetStatus(result + (string.IsNullOrEmpty(manager.LastError) ? "" : ": " + manager.LastError));
            }
            UpdateSensor();
        }

        void UpdateSensor()
        {
            int count = manager.Sensors.Count;
            previous.interactable = next.interactable = count > 1;
            sensorAction.interactable = count > 0;
            if (count == 0)
            {
                SetText(sensorIndex, "0 / 0");
                SetText(sensorTitle, "No accessible sensors");
                SetText(sensorDetails, manager.LastError ?? "The firmware returned an empty list.");
                SetText(permissionText, "");
                permissionText.gameObject.SetActive(false);
                SetText(actionLabel, "Start sensor");
                SetText(liveValue, "No sample yet.");
                SetText(liveDetails, "");
                return;
            }

            selected = Mathf.Clamp(selected, 0, count - 1);
            var sensor = manager.Sensors[selected];
            SetText(sensorIndex, (selected + 1) + " / " + count);
            SetText(sensorTitle, sensor.name + " [" + sensor.type + "]");
            SetText(sensorDetails, sensor.vendor + "\n" + sensor.stringType +
                "\nRange: " + sensor.maximumRange + " | Res: " + sensor.resolution +
                "\nPower: " + sensor.powerMilliAmps + " mA | Mode: " + sensor.reportingMode +
                "\nMin delay: " + sensor.minDelayMicroseconds + " us" +
                (sensor.vendorHealthCandidate ? "\nPrivate health type; decoded + raw. Test: max 45 s." : "") +
                "\nRegistration: " + sensor.lastRegistrationResult +
                (sensor.lastRequestedDelayUs >= 0 ? "\nRequested delay: " + sensor.lastRequestedDelayUs + " us" +
                    (sensor.usedDefaultSensor ? " (default sensor)" : " (selected sensor)") : "") +
                (string.IsNullOrEmpty(sensor.lastRegistrationDetail) ? "" : "\n" + sensor.lastRegistrationDetail) +
                (string.IsNullOrEmpty(sensor.lastStopReason) ? "" : "\n" + sensor.lastStopReason));
            string permission = GS37Permissions.RequiredFor(sensor);
            bool permitted = GS37Permissions.Has(permission);
            sensor.permissionGranted = permitted;
            bool listening = manager.IsListening(sensor.id);

            SetText(permissionText, permitted ? "" : "Permission required:\n" + permission);
            permissionText.gameObject.SetActive(!permitted);
            SetText(actionLabel, !permitted ? "Request permission" : listening ? "Stop sensor" : "Start sensor");

            if (manager.TryGetLatest(sensor.id, out var data))
            {
                var values = Array.ConvertAll(data.values ?? new float[0],
                    v => v.ToString("G5", CultureInfo.InvariantCulture));
                string raw = string.Join(", ", values);
                string details = (listening ? "Live" : "Last (stopped)") +
                    " | Accuracy: " + data.accuracy + "\nt(ns): " + data.timestampNanoseconds;
                var metric = GS37Health.MetricFor(data.type);
                if (metric != GS37HealthMetric.Unknown)
                {
                    var reading = GS37Health.Decode(data);
                    string title = metric == GS37HealthMetric.HeartRate ? "Heart rate" :
                        metric == GS37HealthMetric.OxygenSaturation ? "SpO2" : "VP (vendor)";
                    string value = reading.Status.ToString();
                    if (reading.IsAvailable)
                    {
                        value = reading.PrimaryValue.ToString("G5", CultureInfo.InvariantCulture);
                        if (metric == GS37HealthMetric.HeartRate) value += " bpm";
                        else if (metric == GS37HealthMetric.OxygenSaturation) value += " %";
                        else if (reading.HasSecondaryValue)
                            value += " / " + reading.SecondaryValue.ToString("G5", CultureInfo.InvariantCulture);
                    }
                    SetText(liveValue, title + "\n" + value);
                    details += "\nRaw: " + raw;
                }
                else SetText(liveValue, raw);
                SetText(liveDetails, details);
            }
            else
            {
                SetText(liveValue, listening ? "Waiting for event..." : "No sample yet.");
                SetText(liveDetails, "");
            }
        }

        void ResetScroll(int index)
        {
            if (!scrolls[index].gameObject.activeInHierarchy) return;
            Canvas.ForceUpdateCanvases();
            scrolls[index].StopMovement();
            scrolls[index].verticalNormalizedPosition = 1;
        }

        void SetStatus(string value)
        {
            SetText(statusText, value ?? "");
        }

        static void SetText(TMP_Text text, string value)
        {
            value = value ?? "";
            if (text != null && text.text != value) text.text = value;
        }

        static RectTransform NewRect(string name, Transform parent)
        {
            var go = new GameObject(name, typeof(RectTransform));
            go.transform.SetParent(parent, false);
            return (RectTransform)go.transform;
        }

        static void Stretch(RectTransform rect)
        {
            rect.anchorMin = Vector2.zero;
            rect.anchorMax = Vector2.one;
            rect.offsetMin = rect.offsetMax = Vector2.zero;
        }

        static Image AddImage(RectTransform rect, Color color, bool raycastTarget)
        {
            var image = rect.gameObject.AddComponent<Image>();
            image.color = color;
            image.raycastTarget = raycastTarget;
            return image;
        }

        static VerticalLayoutGroup Vertical(RectTransform rect, float spacing)
        {
            var layout = rect.gameObject.AddComponent<VerticalLayoutGroup>();
            layout.spacing = spacing;
            layout.childControlWidth = true;
            layout.childControlHeight = true;
            layout.childForceExpandWidth = true;
            layout.childForceExpandHeight = false;
            return layout;
        }

        static RectTransform Row(RectTransform parent, string name, float height)
        {
            var rect = NewRect(name, parent);
            var element = rect.gameObject.AddComponent<LayoutElement>();
            element.minHeight = element.preferredHeight = height;
            var layout = rect.gameObject.AddComponent<HorizontalLayoutGroup>();
            layout.spacing = 5;
            layout.childControlWidth = layout.childControlHeight = true;
            layout.childForceExpandWidth = true;
            layout.childForceExpandHeight = true;
            return rect;
        }

        RectTransform MakeScrollPage(RectTransform parent, int index, out ScrollRect scroll)
        {
            var rect = NewRect("Page " + index, parent);
            Stretch(rect);
            scroll = rect.gameObject.AddComponent<ScrollRect>();

            var viewport = NewRect("Viewport", rect);
            Stretch(viewport);
            AddImage(viewport, new Color(0, 0, 0, 0), true);
            viewport.gameObject.AddComponent<RectMask2D>();
            var content = NewRect("Content", viewport);
            content.anchorMin = new Vector2(0, 1);
            content.anchorMax = Vector2.one;
            content.pivot = new Vector2(0.5f, 1);
            content.anchoredPosition = Vector2.zero;
            content.sizeDelta = Vector2.zero;

            var layout = Vertical(content, 7);
            layout.padding = new RectOffset(2, 2, 4, 10);
            var fitter = content.gameObject.AddComponent<ContentSizeFitter>();
            fitter.verticalFit = ContentSizeFitter.FitMode.PreferredSize;

            scroll.viewport = viewport;
            scroll.content = content;
            scroll.horizontal = false;
            scroll.vertical = true;
            scroll.movementType = ScrollRect.MovementType.Clamped;
            scroll.inertia = true;
            scroll.scrollSensitivity = 35;
            return content;
        }

        TMP_Text Label(RectTransform parent, string value, float size, bool bold, Color color,
            float minHeight = 0, TextAlignmentOptions alignment = TextAlignmentOptions.TopLeft)
        {
            var rect = NewRect("TMP Text", parent);
            var text = rect.gameObject.AddComponent<TextMeshProUGUI>();
            text.font = fontAsset;
            text.fontSize = size;
            text.fontStyle = bold ? FontStyles.Bold : FontStyles.Normal;
            text.color = color;
            text.alignment = alignment;
            text.enableAutoSizing = false;
            text.enableWordWrapping = true;
            text.richText = false;
            text.raycastTarget = false;
            text.overflowMode = TextOverflowModes.Overflow;
            text.text = value;
            if (minHeight > 0)
                rect.gameObject.AddComponent<LayoutElement>().minHeight = minHeight;
            return text;
        }

        Button MakeButton(RectTransform parent, string caption, Action action,
            out TMP_Text label, float height = 44)
        {
            var rect = NewRect(caption, parent);
            var element = rect.gameObject.AddComponent<LayoutElement>();
            element.minHeight = element.preferredHeight = height;
            element.flexibleWidth = 1;

            var image = AddImage(rect, Surface, true);
            var button = rect.gameObject.AddComponent<Button>();
            button.targetGraphic = image;
            var colors = button.colors;
            colors.normalColor = Color.white;
            colors.highlightedColor = new Color32(225, 239, 255, 255);
            colors.pressedColor = new Color32(163, 196, 233, 255);
            colors.disabledColor = new Color32(130, 143, 160, 255);
            button.colors = colors;
            var navigation = button.navigation;
            navigation.mode = Navigation.Mode.None;
            button.navigation = navigation;
            button.onClick.AddListener(() => action());

            label = Label(rect, caption, 19, true, Foreground, 0, TextAlignmentOptions.Center);
            var labelRect = label.rectTransform;
            Stretch(labelRect);
            labelRect.offsetMin = new Vector2(5, 2);
            labelRect.offsetMax = new Vector2(-5, -2);
            label.enableWordWrapping = true;
            label.overflowMode = TextOverflowModes.Ellipsis;
            return button;
        }
    }
}
