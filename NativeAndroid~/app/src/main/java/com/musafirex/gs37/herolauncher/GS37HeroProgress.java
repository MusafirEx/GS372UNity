package com.musafirex.gs37.herolauncher;

/** Original trial progression. All points arise from newly confirmed motion, not historical totals. */
final class GS37HeroProgress {
    private static final String[] NAMES = {"Dormant", "Awakened", "Scout", "Vanguard", "Sentinel", "Radiant"};
    private static final long[] MILESTONES = {0, 30, 100, 250, 500, 1000};
    private long energy;
    GS37HeroProgress(long energy) {
        if (energy < 0) throw new IllegalArgumentException("negative energy");
        this.energy = energy;
    }
    long energy() { return energy; }
    int phase() {
        int phase = 1;
        for (int i = 1; i < MILESTONES.length; i++) if (energy >= MILESTONES[i]) phase = i+1;
        return phase;
    }
    String name() { return NAMES[phase()-1]; }
    long nextMilestone() { return phase() == MILESTONES.length ? -1 : MILESTONES[phase()]; }
    void reward(int steps, int reps) {
        long added = (long)Math.max(0, steps) + 2L*Math.max(0, reps);
        energy = added > Long.MAX_VALUE-energy ? Long.MAX_VALUE : energy+added;
    }
}
