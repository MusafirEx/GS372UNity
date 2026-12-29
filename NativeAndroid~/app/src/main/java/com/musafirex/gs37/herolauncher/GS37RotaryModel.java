package com.musafirex.gs37.herolauncher;

/** Five visible positions around a six-position ring; the bottom position is reserved. */
final class GS37RotaryModel {
    private final int count;
    private int selected;
    GS37RotaryModel(int count, int initial) {
        if (count < 0) throw new IllegalArgumentException("negative count");
        this.count = count;
        selected = count == 0 ? -1 : Math.floorMod(initial, count);
    }
    int count() { return count; }
    int selected() { return selected; }
    void rotate(int direction) {
        if (count > 0) selected = Math.floorMod(selected + Math.floorMod(direction, count), count);
    }
    int indexAt(int center, int offset) {
        if (count == 0) return -1;
        return Math.floorMod(center + offset, count);
    }
    int visibleAt(int offset) {
        if (count == 0 || offset < -2 || offset > 2) return -1;
        // Use the closest unique slots; favor clockwise in an even-sized menu.
        int n = Math.min(count, 5);
        if (offset < -(n-1)/2 || offset > n/2) return -1;
        return indexAt(selected, offset);
    }
}
