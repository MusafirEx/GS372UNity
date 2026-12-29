package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Explicit, foreground-only accelerometer subscription for GS37.
 * Owned by the Activity; registration, events, UI reads and cleanup use the main looper.
 */
final class GS37StepCounter {
    static final int REQUESTED_DELAY_US = 40_000; // requested 25 Hz, hardware may differ
    private final SensorManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final GS37StepEstimator estimator = new GS37StepEstimator();
    private SensorEventListener activeListener;
    private long samplesAtStart;
    private String idleStatus = "Stopped";
    private String sensorName = "Accelerometer (type 1)";

    GS37StepCounter(Context context) {
        manager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
    }

    GS37StepEstimator getEstimator() { return estimator; }
    boolean isCounting() { return activeListener != null; }
    String getSensorName() { return sensorName; }

    String getStatus() {
        if (!isCounting()) return idleStatus;
        return estimator.getSamples() > samplesAtStart ? "Counting (estimate)" : "Waiting for sensor samples";
    }

    boolean start() {
        if (isCounting()) return true;
        if (manager == null) {
            idleStatus = "SensorManager unavailable";
            return false;
        }
        try {
            Sensor sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (sensor == null) {
                idleStatus = "Accelerometer not exposed";
                return false;
            }
            sensorName = sensor.getName();
            estimator.resetSignal();
            samplesAtStart = estimator.getSamples();
            // A separate listener per start prevents old queued callbacks from
            // being counted after a stop/start or an Activity lifecycle change.
            SensorEventListener listener = new SensorEventListener() {
                @Override public void onSensorChanged(SensorEvent event) {
                    if (activeListener != this || event == null || event.sensor == null ||
                            event.sensor.getType() != Sensor.TYPE_ACCELEROMETER ||
                            event.values == null || event.values.length < 3) return;
                    estimator.push(event.values[0], event.values[1], event.values[2], event.timestamp);
                }

                @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {
                    // Some GS37 accelerometers report accuracy 0 even with valid samples.
                    // Do not discard valid finite readings solely on this status.
                }
            };
            activeListener = listener;
            if (!manager.registerListener(listener, sensor, REQUESTED_DELAY_US, handler)) {
                stop("Accelerometer registration failed");
                return false;
            }
            return true;
        } catch (RuntimeException ex) {
            stop("Accelerometer unavailable: " + ex.getClass().getSimpleName());
            return false;
        }
    }

    void stop(String reason) {
        SensorEventListener previous = activeListener;
        activeListener = null; // invalidate queued callbacks before unregistering
        idleStatus = reason;
        if (manager != null && previous != null) {
            try {
                manager.unregisterListener(previous);
            } catch (RuntimeException ignored) {
                // Lifecycle cleanup must not crash the launcher.
            }
        }
    }

    void reset() {
        estimator.reset();
        samplesAtStart = 0;
    }
}
