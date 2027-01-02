package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDate;

/** One raw accelerometer listener for daily steps and manually selected workouts. Main looper only. */
final class GS37StepCounter {
    static final int REQUESTED_DELAY_US = 40_000;
    static final String PREFS = "gs37_daily_activity";
    private static final int MAX_RECORD_ROWS = 15000;
    private static GS37StepCounter instance;
    private final Context context;
    private final SensorManager manager;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final GS37ActivityEngine engine;
    private final GS37GpsReader gps;
    private final GS37WorkoutHistory history;
    private long workoutStartedMillis;
    private GS37HeroSave heroSave;
    private GS37HeroProgress hero;
    private final GS37EvolutionSound evolutionSound;
    private long lastStepMotionMs;
    private boolean heroDirty;
    private String heroSaveStatus = "Loading";
    private SensorEventListener activeListener;
    private String transition, idleStatus = "Waiting for daily tracking", sensorName = "Accelerometer";
    private boolean wakeLockHeld;
    private long samples, lastTimestamp, workoutStartNanos, workoutEndNanos;
    private double rate, magnitude;
    private BufferedWriter recording;
    private int recordedRows;
    private String recordStatus = "No recording requested";
    private final Runnable saveTick = new Runnable() {
        @Override public void run() {
            if (!isCounting()) return;
            saveDaily();
            saveHero();
            handler.postDelayed(this, 5000);
        }
    };

    private GS37StepCounter(Context context) {
        this.context = context.getApplicationContext();
        evolutionSound=new GS37EvolutionSound(this.context);
        manager = (SensorManager) this.context.getSystemService(Context.SENSOR_SERVICE);
        gps = new GS37GpsReader(this.context);
        history = new GS37WorkoutHistory(this.context);
        prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String today = LocalDate.now().toString();
        engine = new GS37ActivityEngine(prefs.getString("date", today), prefs.getInt("steps", 0));
        engine.rollDay(today);
        engine.setSensitivity(prefs.getFloat("sensitivity", 0.65f));
        try {
            heroSave = new GS37HeroSave(this.context, BuildConfig.PACK_ID);
            hero = heroSave.loadOrCreate();
            heroSaveStatus = "Saved";
        } catch (Exception ex) {
            // Never replace an unreadable save or reward unsaved progression.
            heroSaveStatus = "Save unavailable: " + ex.getClass().getSimpleName();
        }
    }

    static GS37StepCounter shared(Context context) {
        if (instance == null) instance = new GS37StepCounter(context);
        return instance;
    }
    void enableAutoStart() { prefs.edit().putBoolean("auto_start", true).apply(); }
    static boolean autoStartEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto_start", false);
    }
    boolean isTransitioning() { return transition != null; }
    void setTransition(String status) { transition = status; }
    void clearTransition() { transition = null; }
    boolean isWakeLockHeld() { return wakeLockHeld; }
    void setWakeLockHeld(boolean held) { wakeLockHeld = held; }
    boolean isCounting() { return activeListener != null; }
    String getSensorName() { return sensorName; }
    int getDailySteps() { engine.rollDay(LocalDate.now().toString()); return engine.dailySteps(); }
    GS37ActivityEngine getEngine() { return engine; }
    GS37GpsReader getGps() { return gps; }
    GS37WorkoutHistory getHistory() { return history; }
    GS37HeroProgress getHero() { return hero; }
    boolean recentlyWalking(){return lastStepMotionMs>0 && SystemClock.elapsedRealtime()-lastStepMotionMs<1500;}
    void finishPortrait(int phase){if(hero!=null&&hero.completePortrait(phase)){heroDirty=true;saveHero();}}
    String getHeroSaveStatus() { return heroSaveStatus; }
    private void saveHero() {
        if (hero == null || !heroDirty) return;
        try {
            heroSave.save(hero);
            heroDirty = false;
            heroSaveStatus = "Saved";
        } catch (Exception ex) {
            heroSaveStatus = "Save retry: " + ex.getClass().getSimpleName();
        }
    }
    private void rewardHero(int steps, int reps) {
        if (hero == null || (steps <= 0 && reps <= 0)) return;
        int oldPhase = hero.phase();
        hero.reward(steps, reps);
        heroDirty = true;
        heroSaveStatus = "Pending save";
        if (hero.phase() != oldPhase) {saveHero();evolutionSound.play();}
    }
    long getSamples() { return samples; }
    double getRate() { return rate; }
    double getMagnitude() { return magnitude; }
    String getRecordStatus() { return recordStatus; }
    File getRecordFile() { return new File(context.getFilesDir(), "latest-activity.csv"); }
    long getWorkoutSeconds() {
        if (workoutStartNanos == 0) return 0;
        long end = engine.isTraining() ? SystemClock.elapsedRealtimeNanos() : workoutEndNanos;
        return Math.max(0, (end-workoutStartNanos)/1_000_000_000L);
    }

    String getStatus() {
        if (transition != null) return transition;
        if (!isCounting()) return idleStatus;
        return samples > 0 ? "Daily tracking active (estimate)" : "Waiting for sensor samples";
    }
    void setSensitivity(double value) {
        if (engine.isTraining()) return;
        engine.setSensitivity(value);
        saveDaily();
    }

    private void saveDaily() {
        getDailySteps();
        String day = engine.day();
        int steps = engine.dailySteps();
        float sensitivity = (float)engine.sensitivity();
        if (day.equals(prefs.getString("date", "")) && steps == prefs.getInt("steps", -1) &&
                sensitivity == prefs.getFloat("sensitivity", -1f)) return;
        prefs.edit().putString("date", day).putInt("steps", steps)
                .putFloat("sensitivity", sensitivity).apply();
    }

    boolean startWorkout(GS37ActivityEngine.Mode mode, boolean record) {
        if (!isCounting() || !engine.start(mode)) return false;
        workoutStartNanos = SystemClock.elapsedRealtimeNanos();
        workoutEndNanos = 0;
        workoutStartedMillis = System.currentTimeMillis();
        gps.reset();
        if (mode == GS37ActivityEngine.Mode.RUNNING) {
            String unavailable=gps.availability();
            if (unavailable!=null) gps.fail(unavailable);
            else if (!GS37StepService.enableWorkoutGps()) gps.fail("GPS foreground service unavailable");
            else if (!gps.start()) GS37StepService.disableWorkoutGps();
        }
        recordedRows = 0;
        recordStatus = "Not recording";
        if (record) {
            try {
                recording = new BufferedWriter(new FileWriter(getRecordFile(), false));
                recording.write("mode,elapsed_sensor_ns,x_m_s2,y_m_s2,z_m_s2,workout_count,daily_steps\n");
                recordStatus = "Recording CSV";
            } catch (IOException ex) {
                closeRecording("CSV unavailable: " + ex.getClass().getSimpleName());
            }
        }
        saveDaily();
        return true;
    }

    void stopWorkout() { finishWorkout(false); }

    private void finishWorkout(boolean interrupted) {
        if (!engine.isTraining()) return;
        GS37ActivityEngine.Mode mode=engine.mode();
        engine.stop();
        workoutEndNanos = SystemClock.elapsedRealtimeNanos();
        gps.stop();
        if (mode == GS37ActivityEngine.Mode.RUNNING) GS37StepService.disableWorkoutGps();
        history.add(mode,workoutStartedMillis,getWorkoutSeconds(),engine.count(),
                mode == GS37ActivityEngine.Mode.RUNNING ? gps.metrics.distanceMeters() : Double.NaN,interrupted);
        if (recording != null) closeRecording("CSV saved: " + recordedRows + " samples");
        saveDaily();
        saveHero();
    }

    private void closeRecording(String status) {
        BufferedWriter writer = recording;
        recording = null;
        recordStatus = status;
        if (writer != null) try { writer.close(); } catch (IOException ex) {
            recordStatus = "CSV close failed";
        }
    }

    private void writeSample(float x, float y, float z, long ns) {
        if (recording == null) return;
        try {
            recording.write(engine.mode().name() + "," + (ns-workoutStartNanos) + "," +
                    x + "," + y + "," + z + "," + engine.count() + "," + engine.dailySteps() + "\n");
            recordedRows++;
            if (recordedRows % 125 == 0) recording.flush();
            if (recordedRows >= MAX_RECORD_ROWS) closeRecording("CSV limit reached: " + recordedRows + " samples");
        } catch (IOException ex) {
            closeRecording("CSV write failed");
        }
    }

    boolean start() {
        clearTransition();
        if (isCounting()) return true;
        if (manager == null) { idleStatus = "SensorManager unavailable"; return false; }
        try {
            Sensor sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (sensor == null) { idleStatus = "Accelerometer not exposed"; return false; }
            sensorName = sensor.getName();
            engine.resetSignal();
            samples = lastTimestamp = 0;
            rate = magnitude = 0;
            SensorEventListener listener = new SensorEventListener() {
                @Override public void onSensorChanged(SensorEvent event) {
                    if (activeListener != this || event == null || event.sensor == null ||
                            event.sensor.getType() != Sensor.TYPE_ACCELEROMETER ||
                            event.values == null || event.values.length < 3) return;
                    float x = event.values[0], y = event.values[1], z = event.values[2];
                    long ns = event.timestamp;
                    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || ns <= 0 || ns == lastTimestamp) return;
                    if (engine.isTraining() && ns < workoutStartNanos) return;
                    if (lastTimestamp > 0 && ns > lastTimestamp && ns-lastTimestamp <= 500_000_000L) {
                        double instant = 1e9/(ns-lastTimestamp);
                        rate = rate <= 0 ? instant : rate + 0.1*(instant-rate);
                    } else rate = 0;
                    lastTimestamp = ns;
                    samples++;
                    magnitude = Math.sqrt((double)x*x + (double)y*y + (double)z*z);
                    engine.rollDay(LocalDate.now().toString());
                    int before = engine.count();
                    int delta = engine.push(x,y,z,ns);
                    int reps = engine.isTraining() && !engine.mode().isSteps() ? Math.max(0, engine.count()-before) : 0;
                    if(delta>0)lastStepMotionMs=SystemClock.elapsedRealtime();
                    rewardHero(delta, reps);
                    if (engine.isTraining()) writeSample(x,y,z,ns);
                }
                @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
            };
            activeListener = listener;
            if (!manager.registerListener(listener, sensor, REQUESTED_DELAY_US, handler)) {
                stop("Accelerometer registration failed");
                return false;
            }
            handler.removeCallbacks(saveTick);
            handler.postDelayed(saveTick, 5000);
            return true;
        } catch (RuntimeException ex) {
            stop("Accelerometer unavailable: " + ex.getClass().getSimpleName());
            return false;
        }
    }

    void stop(String reason) {
        SensorEventListener previous = activeListener;
        activeListener = null;
        idleStatus = reason;
        clearTransition();
        handler.removeCallbacks(saveTick);
        finishWorkout(true);
        saveDaily();
        saveHero();
        if (manager != null && previous != null)
            try { manager.unregisterListener(previous); } catch (RuntimeException ignored) {}
    }
}
