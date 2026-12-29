package com.musafirex.gs37.herolauncher;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/** Restore only automatic daily tracking once the launcher has been opened at least once. */
public final class GS37BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) ||
                !GS37StepCounter.autoStartEnabled(context)) return;
        if (Build.VERSION.SDK_INT >= 34 &&
                context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return;
        GS37StepService.requestStart(context);
    }
}
