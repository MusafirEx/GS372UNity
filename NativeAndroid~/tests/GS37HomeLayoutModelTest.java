package com.musafirex.gs37.herolauncher;

public final class GS37HomeLayoutModelTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < .0001f, message + ": " + actual);
    }

    public static void main(String[] args) {
        float[][] z = GS37HomeLayoutModel.ZONES;
        check(z.length == 8, "Eight Home children in display order");
        near(GS37HomeLayoutModel.center(240), 120, "GS37 center X");
        near(GS37HomeLayoutModel.center(282), 141, "GS37 center Y");
        near(GS37HomeLayoutModel.center(283), 141.5f, "Odd viewport center");
        near((z[3][0]+z[3][2])*.5f, .5f, "Hero center X");
        near((z[3][1]+z[3][3])*.5f, .5f, "Hero center Y");
        float ring = GS37HomeLayoutModel.ringDiameter(240,282);
        check(ring > 0 && ring <= 240 * .86f && ring <= 282*(z[3][3]-z[3][1]), "Ring fits hero zone");
        check(z[0][2] < .5f && z[1][0] > .5f && z[2][0] > .5f, "Clock left; date and battery right");
        check(z[4][2] < .5f && z[6][0] > .5f, "Name left; steps right");
        near((z[7][0]+z[7][2])*.5f, .5f, "Energy bar horizontally centered");
        check(z[7][1] >= z[5][3], "Energy below pack/phase");
        for (int i=0; i<z.length; i++) {
            float[] a=z[i];
            check(a[0]>=0 && a[1]>=0 && a[2]<=1 && a[3]<=1 && a[0]<a[2] && a[1]<a[3], "Valid zone "+i);
            for(int j=i+1; j<z.length; j++) {
                float[] b=z[j];
                check(a[0]>=b[2] || a[2]<=b[0] || a[1]>=b[3] || a[3]<=b[1], "No overlap "+i+"/"+j);
            }
        }
        near(GS37HomeLayoutModel.energyFill(118,250), .472f, "Photo example (legacy)");
        near(GS37HomeLayoutModel.energyFill(118,2000), .059f, "Rebalanced P3 Energy");
        near(GS37HomeLayoutModel.energyFill(1750,3500), .5f, "Rebalanced P4 Energy");
        near(GS37HomeLayoutModel.energyFill(0,250), 0, "Empty");
        near(GS37HomeLayoutModel.energyFill(-1,250), 0, "Invalid negative");
        near(GS37HomeLayoutModel.energyFill(250,250), 1, "Milestone reached");
        near(GS37HomeLayoutModel.energyFill(300,250), 1, "Clamp");
        near(GS37HomeLayoutModel.energyFill(1000,-1), 1, "Final phase");
        near(GS37HomeLayoutModel.energyFill(0,0), 0, "Unavailable");
        System.out.println("GS37HomeLayoutModelTest passed: " + checks + " checks");
    }
}
