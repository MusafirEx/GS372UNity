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

/** Daily tracking is automatic. Workout sessions can only be started in the Activity. */
public final class GS37StepService extends Service {
    private static final String ACTION_START = "com.musafirex.gs37.herolauncher.START_STEPS";
    private static final String ACTION_STOP_WORKOUT = "com.musafirex.gs37.herolauncher.STOP_WORKOUT";
    private static final String CHANNEL_ID = "gs37_step_tracking";
    private static final int NOTIFICATION_ID = 3714;
    private static GS37StepService active;
    private GS37StepCounter counter;
    private PowerManager.WakeLock wakeLock;
    private boolean foreground;

    static void requestStart(Context context) {
        GS37StepCounter shared = GS37StepCounter.shared(context);
        if (shared.isCounting() || shared.isTransitioning()) return;
        shared.setTransition("Starting daily tracking...");
        try {
            context.startForegroundService(new Intent(context, GS37StepService.class).setAction(ACTION_START));
        } catch (RuntimeException ex) {
            shared.stop("Unable to start tracking: " + ex.getClass().getSimpleName());
        }
    }

    static void refreshNotification() {
        if (active == null || !active.foreground) return;
        try {
            NotificationManager manager = active.getSystemService(NotificationManager.class);
            if (manager != null) manager.notify(NOTIFICATION_ID, active.makeNotification());
        } catch (RuntimeException ignored) {}
    }

    private int dailyType() {
        return Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH : 0;
    }

    // Called only from the manually started visible Running page; never at boot.
    static boolean enableWorkoutGps() {
        if (active == null || !active.foreground) return false;
        try {
            if (Build.VERSION.SDK_INT >= 29)
                active.startForeground(NOTIFICATION_ID, active.makeNotification(),
                        active.dailyType() | ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            return true;
        } catch (RuntimeException ignored) { return false; }
    }

    static void disableWorkoutGps() {
        if (active == null || !active.foreground || Build.VERSION.SDK_INT < 29) return;
        try { active.startForeground(NOTIFICATION_ID, active.makeNotification(), active.dailyType()); }
        catch (RuntimeException ignored) { /* subscription was already removed */ }
    }

    @Override public void onCreate() {
        super.onCreate();
        counter = GS37StepCounter.shared(this);
        active = this;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        boolean stopWorkout = intent != null && ACTION_STOP_WORKOUT.equals(intent.getAction());
        if (intent != null && !stopWorkout && !ACTION_START.equals(intent.getAction())) {
            shutDown("Stopped"); return START_NOT_STICKY;
        }
        if (foreground && counter.isCounting()) {
            if (stopWorkout) counter.stopWorkout();
            counter.clearTransition();
            refreshNotification();
            return START_STICKY;
        }
        if (!GS37StepCounter.autoStartEnabled(this)) {
            shutDown("Daily tracking not initialized"); return START_NOT_STICKY;
        }
        try {
            NotificationManager notifications = getSystemService(NotificationManager.class);
            if (notifications == null) throw new IllegalStateException("NotificationManager unavailable");
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Step tracking", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Automatic daily steps and manually started workouts.");
            notifications.createNotificationChannel(channel);
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(NOTIFICATION_ID, makeNotification(), dailyType());
            else startForeground(NOTIFICATION_ID, makeNotification());
            foreground = true;
            PowerManager power = getSystemService(PowerManager.class);
            if (power == null) throw new IllegalStateException("PowerManager unavailable");
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GS37:StepTracking");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
            counter.setWakeLockHeld(wakeLock.isHeld());
            if (!counter.start()) { shutDown(counter.getStatus()); return START_NOT_STICKY; }
            // A recreated service resumes daily steps only; it never creates a workout.
            if (stopWorkout) counter.stopWorkout();
            refreshNotification();
            return START_STICKY;
        } catch (RuntimeException ex) {
            shutDown("Tracking unavailable: " + ex.getClass().getSimpleName());
            return START_NOT_STICKY;
        }
    }

    private Notification makeNotification() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent open = new Intent(this, HeroLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openApp = PendingIntent.getActivity(this, 3714, open, flags);
        GS37ActivityEngine engine = counter.getEngine();
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_directions)
                .setContentTitle("HeroLauncher daily steps")
                .setContentText(engine.isTraining() ? engine.mode().label + " workout active"
                        : "Daily counting active. Open Activity to start a workout.")
                .setContentIntent(openApp).setOngoing(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE);
        if (engine.isTraining()) {
            Intent stop = new Intent(this, GS37StepService.class).setAction(ACTION_STOP_WORKOUT);
            PendingIntent stopTracking = PendingIntent.getService(this, 3715, stop, flags);
            builder.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop workout", stopTracking).build());
        }
        return builder.build();
    }

    private void releaseWakeLock() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); }
        catch (RuntimeException ignored) {}
        finally { wakeLock = null; if (counter != null) counter.setWakeLockHeld(false); }
    }
    private void shutDown(String reason) {
        counter.stop(reason);
        releaseWakeLock();
        if (foreground) stopForeground(STOP_FOREGROUND_REMOVE);
        foreground = false;
        stopSelf();
    }
    @Override public void onDestroy() {
        if (counter != null && (counter.isCounting() || counter.isTransitioning())) counter.stop("Daily tracking stopped");
        releaseWakeLock();
        if (foreground) stopForeground(STOP_FOREGROUND_REMOVE);
        foreground = false;
        if (active == this) active = null;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
