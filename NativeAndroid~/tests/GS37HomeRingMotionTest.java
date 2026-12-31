package com.musafirex.gs37.herolauncher;

public final class GS37HomeRingMotionTest {
    private static int checks;
    private static void check(long ms, float expected) {
        checks++;
        float actual = GS37HomeRingMotion.angleAt(ms);
        if (Math.abs(actual-expected) > .0001f)
            throw new AssertionError(ms+" ms: expected "+expected+", got "+actual);
    }
    public static void main(String[] args) {
        check(0,0); check(1000,6); check(2000,12); check(15000,90);
        check(30000,180); check(45000,270); check(59999,359.994f);
        check(60000,0); check(61000,6); check(120000,0);
        check(123456789000L,54);
        check(-1000,354);
        System.out.println("GS37HomeRingMotionTest: "+checks+" checks passed");
    }
}
