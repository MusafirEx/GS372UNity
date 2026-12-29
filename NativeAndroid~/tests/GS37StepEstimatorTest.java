package com.musafirex.gs37.herolauncher;

import java.util.function.DoubleUnaryOperator;

/** Standalone JVM regression tests: no Android runtime, Gradle test or network required. */
public final class GS37StepEstimatorTest {
    private static int assertions;
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private static int feed(GS37StepEstimator e, int rate, int seconds, long start, int axis,
                            DoubleUnaryOperator signal) {
        int delta = 0;
        for (int i = 0; i < rate * seconds; i++) {
            double t = (double)i / rate;
            float magnitude = (float)signal.applyAsDouble(t);
            long ts = start + Math.round(t * 1_000_000_000.0);
            delta += e.push(axis == 0 ? magnitude : 0, axis == 1 ? magnitude : 0,
                    axis == 2 ? magnitude : 0, ts);
        }
        return delta;
    }

    private static double walking(double t) {
        return t < 2 ? 9.5 : 9.5 + 1.7 * Math.sin(4 * Math.PI * (t - 2));
    }

    public static void main(String[] args) {
        for (int rate : new int[] {25, 50, 100}) {
            GS37StepEstimator e = new GS37StepEstimator();
            feed(e, rate, 10, 1_000_000_000L, 2, t -> 9.7 + 0.02 * Math.sin(t * 19));
            check(e.getSteps() == 0, "stationary noise " + rate);
            check(e.getSamples() == rate * 10L, "sample count " + rate);
            check(Math.abs(e.getEstimatedHz() - rate) < 0.01, "estimated frequency " + rate);
            e.reset();
            int delta = feed(e, rate, 12, 1_000_000_000L, 2, GS37StepEstimatorTest::walking);
            check(e.getSteps() >= 18 && e.getSteps() <= 20, "cadence " + rate + ": " + e.getSteps());
            check(delta == e.getSteps(), "confirmed deltas " + rate);
            int expected = e.getSteps();
            e.reset();
            feed(e, rate, 12, 1_000_000_000L, 0, GS37StepEstimatorTest::walking);
            check(e.getSteps() == expected, "orientation independence " + rate);
            e.reset();
            feed(e, rate, 5, 1_000_000_000L, 2,
                    t -> t >= 2 && t < 2.6 ? 9.5 + 1.7 * Math.sin(4 * Math.PI * (t - 2)) : 9.5);
            check(e.getSteps() == 0, "isolated movement " + rate);
        }

        GS37StepEstimator e = new GS37StepEstimator();
        e.push(Float.NaN, 0, 0, 1);
        e.push(0, Float.POSITIVE_INFINITY, 0, 2);
        e.push(0, 0, 9.7f, 0);
        e.push(0, 0, 9.7f, 10);
        e.push(0, 0, 9.7f, 10);
        check(e.getSamples() == 1 && e.getSteps() == 0, "invalid and duplicate timestamp");
        e.reset();
        feed(e, 25, 7, 1_000_000_000L, 2, GS37StepEstimatorTest::walking);
        int confirmed = e.getSteps();
        check(confirmed > 0, "interruption initial steps");
        e.push(0, 0, 9.5f, 30_000_000_000L);
        check(e.getSteps() == confirmed && e.getEstimatedHz() == 0, "gap reset");
        e.push(0, 0, 9.5f, 2_000_000_000L);
        check(e.getSteps() == confirmed && e.getEstimatedHz() == 0, "reversed clock");
        e.resetSignal();
        check(e.getSteps() == confirmed, "restart keeps confirmed total");
        e.setThreshold(0);
        check(e.getThreshold() == 0.2, "minimum sensitivity threshold");
        e.setThreshold(8);
        check(e.getThreshold() == 3.0, "maximum sensitivity threshold");
        e.setThreshold(Double.NaN);
        check(e.getThreshold() == 3.0, "invalid threshold");
        e.reset();
        check(e.getSteps() == 0 && e.getSamples() == 0 && e.getThreshold() == 3.0, "reset count");
        System.out.println("GS37StepEstimator: " + assertions + " assertions passed");
    }
}
