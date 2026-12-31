package com.musafirex.gs37.herolauncher;

/** Clockwise motion based on a monotonic clock, independent of drawing frame rate. */
final class GS37HomeRingMotion {
    static final long PERIOD_MS = 60_000;
    static float angleAt(long monotonicMillis) {
        return Math.floorMod(monotonicMillis, PERIOD_MS) * (360f / PERIOD_MS);
    }
}
