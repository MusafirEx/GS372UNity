using MusafirEx.GS37;
using UnityEngine;

// Optional API example. Add to a separate GameObject with the manager assigned.
public sealed class GS37SensorExample : MonoBehaviour
{
    [SerializeField] GS37SensorManager manager;
    [SerializeField] int sensorType = GS37SensorType.Accelerometer;
    int activeId = -1;

    public void StartExample()
    {
        StopExample();
        if (manager == null) return;
        if (manager.Sensors.Count == 0 && !manager.Scan())
        {
            Debug.LogWarning(manager.LastError);
            return;
        }
        var sensor = manager.FindFirst(sensorType);
        if (sensor == null)
        {
            Debug.Log("Requested sensor is unavailable.");
            return;
        }
        var result = manager.StartListening(sensor.id);
        if (result == GS37ListenResult.PermissionRequired)
        {
            GS37Permissions.Request(GS37Permissions.RequiredFor(sensor));
            Debug.Log("Grant permission and call StartExample again.");
        }
        else if (result == GS37ListenResult.Started)
        {
            activeId = sensor.id;
            manager.SampleReceived += OnSample;
        }
        else Debug.Log(result + ": " + manager.LastError);
    }

    void OnSample(GS37SensorData sample)
    {
        if (sample.sensorId == activeId)
            Debug.Log("Sensor " + sample.type + ": " + string.Join(", ", sample.values));
    }

    public void StopExample()
    {
        if (manager != null)
        {
            manager.SampleReceived -= OnSample;
            if (activeId >= 0) manager.StopListening(activeId);
        }
        activeId = -1;
    }

    void OnDisable() => StopExample();
}
