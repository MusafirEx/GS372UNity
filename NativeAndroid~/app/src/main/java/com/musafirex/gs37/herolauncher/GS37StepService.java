package com.musafirex.gs37.herolauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Explicit user-started step session, independent of launcher Activity visibility.
 * Same-process, main-looper ownership; no boot receiver or automatic restart.
 */
public final class GS37StepService extends Service {
    private static final String ACTION_START = "com.musafirex.gs37.herolauncher.START_STEPS";
    private static final String ACTION_STOP = "com.musafirex.gs37.herolauncher.STOP_STEPS";
    private static final String CHANNEL_ID = "gs37_step_tracking";
    private static final int NOTIFICATION_ID = 3714;
    private GS37StepCounter counter;
    private PowerManager.WakeLock wakeLock;
    private boolean foreground;

    /** Called from a visible Activity, only after required permissions are granted. */
    static void requestStart(Context context) {
        GS37StepCounter shared = GS37StepCounter.shared(context);
        if (shared.isCounting() || shared.isTransitioning()) return;
        shared.setTransition("Starting step service...");
        try {
            context.startForegroundService(new Intent(context, GS37StepService.class).setAction(ACTION_START));
        } catch (RuntimeException ex) {
            shared.stop("Unable to start tracking: " + ex.getClass().getSimpleName());
        }
    }

    static void requestStop(Context context) {
        GS37StepCounter shared = GS37StepCounter.shared(context);
        if (shared.isTransitioning()) return;
        shared.setTransition("Stopping step service...");
        try {
            if (!context.stopService(new Intent(context, GS37StepService.class))) {
                shared.stop("Stopped");
            }
        } catch (RuntimeException ex) {
            shared.clearTransition();
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        counter = GS37StepCounter.shared(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || !ACTION_START.equals(intent.getAction())) {
            // Explicit Stop action, or unexpected invocation: never start tracking.
            shutDown("Stopped");
            return START_NOT_STICKY;
        }

        if (foreground && counter.isCounting()) {
            counter.clearTransition();
            return START_NOT_STICKY;
        }

        try {
            NotificationManager notifications = getSystemService(NotificationManager.class);
            if (notifications == null) throw new IllegalStateException("NotificationManager unavailable");
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Step tracking", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows when GS37 is counting steps; includes a Stop action.");
            notifications.createNotificationChannel(channel);

            Notification notification = makeNotification();
            // Android 14+ requires the health foreground-service type and one of
            // its qualifying permissions. Android 8.1 uses the original overload.
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            foreground = true;

            PowerManager power = getSystemService(PowerManager.class);
            if (power == null) throw new IllegalStateException("PowerManager unavailable");
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GS37:StepTracking");
            wakeLock.setReferenceCounted(false);
            // Only held during an explicitly started session; released on Stop,
            // failed registration, and onDestroy. Display is not kept on.
            wakeLock.acquire();
            counter.setWakeLockHeld(wakeLock.isHeld());

            if (!counter.start()) {
                shutDown(counter.getStatus());
            }
        } catch (RuntimeException ex) {
            shutDown("Tracking unavailable: " + ex.getClass().getSimpleName());
        }
        return START_NOT_STICKY;
    }

    private Notification makeNotification() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent open = new Intent(this, HeroLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openApp = PendingIntent.getActivity(this, 3714, open, flags);
        Intent stop = new Intent(this, GS37StepService.class).setAction(ACTION_STOP);
        PendingIntent stopTracking = PendingIntent.getService(this, 3715, stop, flags);
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_directions)
                .setContentTitle("HeroLauncher step tracking")
                .setContentText("Counting while screen is off. Stop to save battery.")
                .setContentIntent(openApp)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
                        "Stop", stopTracking).build())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (RuntimeException ignored) {
            // An already-released vendor wake lock must not prevent service cleanup.
        } finally {
            wakeLock = null;
            if (counter != null) counter.setWakeLockHeld(false);
        }
    }

    private void shutDown(String reason) {
        if (counter != null) counter.stop(reason);
        releaseWakeLock();
        if (foreground) stopForeground(STOP_FOREGROUND_REMOVE);
        foreground = false;
        stopSelf();
    }

    @Override public void onDestroy() {
        if (counter != null && (counter.isCounting() || counter.isTransitioning())) {
            counter.stop("Stopped");
        }
        releaseWakeLock();
        if (foreground) stopForeground(STOP_FOREGROUND_REMOVE);
        foreground = false;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
