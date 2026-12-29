package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorManager;

/** Native counterpart of Unity's GS37SensorType and scan metadata. No sampling or permissions requested. */
final class GS37SensorCatalog {
    static final int VENDOR_HEART_RATE = 65599;
    static final int VENDOR_SPO2 = 65596;
    static final int VENDOR_VP = 65598;

    static String describe(Context context) {
        SensorManager manager = (SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        if (manager == null) return "SensorManager unavailable";
        StringBuilder result = new StringBuilder();
        for (Sensor sensor : manager.getSensorList(Sensor.TYPE_ALL)) {
            result.append(sensor.getName()).append(" [").append(sensor.getType()).append("]\n")
                .append(sensor.getVendor()).append(" | ").append(sensor.getStringType()).append("\n")
                .append("Min delay: ").append(sensor.getMinDelay()).append(" us\n\n");
        }
        if (result.length() == 0) result.append("No visible sensors\n");
        result.append("Standard step counter: ")
            .append(manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null ? "Available" : "Not exposed");
        return result.toString();
    }
}
