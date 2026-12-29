package com.musafirex.gs37.herolauncher;

/**
 * Native port of this repository's Runtime/GS37StepEstimator.cs.
 * An experimental orientation-independent estimate, not a hardware step counter.
 * All methods are called serially by the owner. Timestamps are sensor nanoseconds.
 */
public final class GS37StepEstimator {
    private final double minInterval, maxInterval;
    private static final double WARMUP_SECONDS = 0.5;
    private static final int REQUIRED_CADENCE = 3;
    private static final double MAX_SAMPLE_GAP = 0.5;

    private double threshold = 0.65;
    private double smooth, baseline, elapsed, lastCandidate = Double.NEGATIVE_INFINITY;
    private long lastTimestamp;
    private int cadence;
    private boolean initialized, armed, cadenceConfirmed;
    private int steps;
    private long samples;
    private double estimatedHz, magnitude, filteredMagnitude;

    public GS37StepEstimator() { this(0.28, 1.5, 0.65); }

    GS37StepEstimator(double minInterval, double maxInterval, double threshold) {
        this.minInterval = minInterval;
        this.maxInterval = maxInterval;
        setThreshold(threshold);
    }

    public int getSteps() { return steps; }
    public long getSamples() { return samples; }
    public double getEstimatedHz() { return estimatedHz; }
    public double getMagnitude() { return magnitude; }
    public double getFilteredMagnitude() { return filteredMagnitude; }
    public double getThreshold() { return threshold; }

    public void setThreshold(double value) {
        if (!Double.isFinite(value)) return;
        threshold = Math.max(0.2, Math.min(3.0, value));
        resetSignal();
    }

    public void reset() {
        steps = 0;
        samples = 0;
        resetSignal();
    }

    /** Reset unfinished cadence/filter while keeping the confirmed session count. */
    public void resetSignal() {
        initialized = armed = cadenceConfirmed = false;
        lastCandidate = Double.NEGATIVE_INFINITY;
        cadence = 0;
        elapsed = smooth = baseline = estimatedHz = magnitude = filteredMagnitude = 0;
        lastTimestamp = 0;
    }

    /** Returns newly confirmed steps; the first confirmed cadence returns three. */
    public int push(float x, float y, float z, long timestampNanoseconds) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) ||
                timestampNanoseconds <= 0) return 0;
        double nextMagnitude = Math.sqrt((double)x * x + (double)y * y + (double)z * z);
        if (initialized && timestampNanoseconds <= lastTimestamp) {
            if (timestampNanoseconds < lastTimestamp) resetSignal();
            else return 0;
        }
        samples++;
        if (!initialized) {
            begin(nextMagnitude, timestampNanoseconds);
            return 0;
        }

        double dt = (timestampNanoseconds - lastTimestamp) * 1e-9;
        if (dt > MAX_SAMPLE_GAP) {
            resetSignal();
            begin(nextMagnitude, timestampNanoseconds);
            return 0;
        }
        lastTimestamp = timestampNanoseconds;
        elapsed += dt;
        magnitude = nextMagnitude;
        double rate = 1.0 / dt;
        estimatedHz = estimatedHz <= 0 ? rate : estimatedHz + 0.1 * (rate - estimatedHz);

        smooth += (1 - Math.exp(-dt / 0.055)) * (magnitude - smooth);
        baseline += (1 - Math.exp(-dt / 0.8)) * (smooth - baseline);
        double signal = smooth - baseline;
        filteredMagnitude = signal;
        if (elapsed < WARMUP_SECONDS) return 0;

        if (signal <= -threshold * 0.4) armed = true;

        if (cadence > 0 && elapsed - lastCandidate > maxInterval) {
            cadence = 0;
            cadenceConfirmed = false;
        }
        if (!armed || signal < threshold) return 0;
        armed = false;
        double interval = elapsed - lastCandidate;
        if (interval < minInterval) return 0;
        if (cadence == 0) {
            cadence = 1;
            lastCandidate = elapsed;
            return 0;
        }
        lastCandidate = elapsed;
        if (!cadenceConfirmed) {
            cadence++;
            if (cadence < REQUIRED_CADENCE) return 0;
            cadenceConfirmed = true;
            steps += REQUIRED_CADENCE;
            return REQUIRED_CADENCE;
        }
        steps++;
        return 1;
    }

    private void begin(double value, long timestampNanoseconds) {
        initialized = true;
        lastTimestamp = timestampNanoseconds;
        smooth = baseline = magnitude = value;
    }
}
