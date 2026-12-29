package com.musafirex.gs37.herolauncher;

/** Plain Java session and local-calendar day accounting. No automatic workout classification. */
final class GS37ActivityEngine {
    enum Mode {
        WALKING("Walking", "steps", "Walk normally."),
        RUNNING("Running", "steps", "Run normally. Faster cadence is accepted."),
        PUNCHING("Punching", "punches", "Use the watch hand; return to rest between punches."),
        SIT_UP("Sit-up", "reps", "Start lying down, keep the watch arm against the chest."),
        SQUAT("Squat", "reps", "Keep wrist position consistent; settle briefly between reps."),
        PUSH_UP("Push-up", "reps", "Keep wrist position consistent; settle briefly between reps.");
        final String label, unit, hint;
        Mode(String label, String unit, String hint) {
            this.label = label; this.unit = unit; this.hint = hint;
        }
        boolean isSteps() { return this == WALKING || this == RUNNING; }
        @Override public String toString() { return label; }
    }

    final GS37StepEstimator dailySignal = new GS37StepEstimator();
    private GS37StepEstimator trainingSteps;
    private GS37RepEstimator trainingReps;
    private String day;
    private int dailySteps, count;
    private Mode mode;
    private boolean training;
    private double sensitivity = 0.65;
    private long samples;

    GS37ActivityEngine(String day, int dailySteps) {
        this.day = day;
        this.dailySteps = Math.max(0, dailySteps);
    }
    String day() { return day; }
    int dailySteps() { return dailySteps; }
    int count() { return count; }
    long samples() { return samples; }
    Mode mode() { return mode; }
    boolean isTraining() { return training; }
    double sensitivity() { return sensitivity; }

    void rollDay(String currentDay) {
        if (day.equals(currentDay)) return;
        day = currentDay;
        dailySteps = 0;
        // Discard pending pre-midnight cadence, not confirmed workout totals.
        dailySignal.resetSignal();
        if (trainingSteps != null) trainingSteps.resetSignal();
    }

    boolean start(Mode selected) {
        if (training || selected == null) return false;
        mode = selected;
        training = true;
        count = 0;
        samples = 0;
        dailySignal.resetSignal();
        trainingSteps = mode == Mode.WALKING ? new GS37StepEstimator(0.28, 1.5, sensitivity)
                : mode == Mode.RUNNING ? new GS37StepEstimator(0.18, 0.9, sensitivity * 1.35) : null;
        trainingReps = mode.isSteps() ? null : new GS37RepEstimator(mode);
        return true;
    }

    void stop() {
        if (!training) return;
        training = false;
        trainingSteps = null;
        trainingReps = null;
        dailySignal.resetSignal();
    }

    void resetSignal() {
        dailySignal.resetSignal();
        if (trainingSteps != null) trainingSteps.resetSignal();
        if (trainingReps != null) trainingReps.resetSignal();
    }

    void setSensitivity(double threshold) {
        if (!Double.isFinite(threshold)) return;
        sensitivity = Math.max(0.2, Math.min(2.2, threshold));
        dailySignal.setThreshold(sensitivity);
        if (trainingSteps != null)
            trainingSteps.setThreshold(mode == Mode.RUNNING ? sensitivity * 1.35 : sensitivity);
    }

    /** Returns the daily step delta. Workout step deltas are added only once. */
    int push(float x, float y, float z, long timestamp) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || timestamp <= 0) return 0;
        int delta = 0;
        if (!training) delta = dailySignal.push(x, y, z, timestamp);
        else {
            samples++;
            if (mode.isSteps()) {
                delta = trainingSteps.push(x, y, z, timestamp);
                count += delta;
            } else {
                // Deliberately exclude wrist exercises from daily step estimation.
                count += trainingReps.push(x, y, z, timestamp);
            }
        }
        dailySteps += delta;
        return delta;
    }
}
