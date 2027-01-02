package com.musafirex.gs37.herolauncher;

/** Pure-Java Home geometry and energy fill calculations. Coordinates are viewport fractions. */
final class GS37HomeLayoutModel {
    static final int HERO = 3;
    // clock, battery, date, hero, name, pack/phase, daily steps, energy.
    static final float[][] ZONES = {
        {.07f,.17f,.39f,.265f},
        {.64f,.17f,.93f,.215f},
        {.61f,.215f,.93f,.265f},
        {.07f,.266f,.93f,.734f},
        {.07f,.756f,.46f,.825f},
        {.15f,.835f,.85f,.895f},
        {.57f,.756f,.93f,.825f},
        {.18f,.904f,.82f,.960f}
    };

    static float center(int extent) { return extent * .5f; }

    static float ringDiameter(int width, int height) {
        return Math.min(width * .86f, height * (ZONES[HERO][3] - ZONES[HERO][1]) * .98f);
    }

    static float energyFill(long current, long target) {
        if (target < 0) return 1f; // final evolution, no next milestone
        if (target == 0 || current <= 0) return 0f;
        return Math.min(1f, current / (float)target);
    }
}
