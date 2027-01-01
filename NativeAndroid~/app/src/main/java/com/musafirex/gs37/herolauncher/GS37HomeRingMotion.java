package com.musafirex.gs37.herolauncher;

/** Pure-Java geometry and signed, monotonic motion for the Home layers. */
final class GS37HomeRingMotion {
    static final int LAYER_COUNT = 3;
    static final int BACKGROUND_COUNT = 3;

    static int speed(int layer) {
        switch (layer) {
            case 0: return 6;  // rotary-3, back
            case 1: return -8; // rotary-2
            case 2: return 4;  // rotary-1, front
            default: throw new IllegalArgumentException("invalid layer");
        }
    }

    static float angleAt(long monotonicMillis, int degreesPerSecond) {
        // Any integer degree/second speed repeats by 360 seconds. Reduce before
        // multiplying, including negative rates, to avoid long-running overflow.
        long millis = Math.floorMod(monotonicMillis, 360_000L);
        return Math.floorMod(millis * degreesPerSecond, 360_000L) / 1000f;
    }

    static int backgroundIndex(int index) {
        return index >= 0 && index < BACKGROUND_COUNT ? index : 0;
    }

    static float fitScale(int width, int height, int imageWidth, int imageHeight) {
        if (width <= 0 || height <= 0 || imageWidth <= 0 || imageHeight <= 0) return 0;
        return Math.min(width / (float)imageWidth, height / (float)imageHeight);
    }
}
