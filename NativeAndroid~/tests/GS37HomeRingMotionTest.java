package com.musafirex.gs37.herolauncher;

public final class GS37HomeRingMotionTest {
    private static int checks;
    private static void eq(float actual, float expected, String name) {
        checks++;
        if (Math.abs(actual-expected) > .0001f)
            throw new AssertionError(name+": expected "+expected+", got "+actual);
    }
    private static void angle(long ms, int layer, float expected) {
        eq(GS37HomeRingMotion.angleAt(ms, GS37HomeRingMotion.speed(layer)),
                expected, "layer "+layer+" at "+ms+" ms");
    }
    public static void main(String[] args) {
        eq(GS37HomeRingMotion.LAYER_COUNT,3,"layer count");
        eq(GS37HomeRingMotion.speed(0),6,"rotary-3");
        eq(GS37HomeRingMotion.speed(1),-8,"rotary-2");
        eq(GS37HomeRingMotion.speed(2),4,"rotary-1");
        angle(0,0,0); angle(0,1,0); angle(0,2,0);
        angle(1000,0,6); angle(1000,1,352); angle(1000,2,4);
        angle(15000,0,90); angle(11250,1,270); angle(22500,2,90);
        angle(59999,0,359.994f); angle(60000,0,0);
        angle(44999,1,.008f); angle(45000,1,0);
        angle(89999,2,359.996f); angle(90000,2,0);
        angle(123456789000L,0,54); angle(-1000,1,8);
        eq(GS37HomeRingMotion.backgroundIndex(-1),0,"invalid negative selection");
        eq(GS37HomeRingMotion.backgroundIndex(3),0,"invalid upper selection");
        eq(GS37HomeRingMotion.backgroundIndex(2),2,"valid selection");
        eq(GS37HomeRingMotion.fitScale(240,282,220,220),240f/220f,"square to watch");
        eq(GS37HomeRingMotion.fitScale(240,282,400,100),.6f,"wide image");
        eq(GS37HomeRingMotion.fitScale(240,282,100,400),.705f,"tall image");
        eq(GS37HomeRingMotion.fitScale(0,0,220,220),0,"empty viewport");
        System.out.println("GS37HomeRingMotionTest: "+checks+" checks passed");
    }
}
