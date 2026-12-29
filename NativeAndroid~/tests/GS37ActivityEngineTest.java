package com.musafirex.gs37.herolauncher;

public final class GS37ActivityEngineTest {
    private static int checks;
    private static long ns = 1_000_000_000L;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static void sample(GS37ActivityEngine e, double x, double y, double z) {
        e.push((float)x,(float)y,(float)z,ns);
        ns += 40_000_000L;
    }
    private static void rest(GS37ActivityEngine e, int ticks) {
        for (int i = 0; i < ticks; i++) sample(e,0,0,9.7);
    }
    private static void steps(GS37ActivityEngine e, double hz, double amplitude, int seconds) {
        rest(e,50);
        for (int i=0;i<seconds*25;i++)
            sample(e,0,0,9.5 + amplitude*Math.sin(2*Math.PI*hz*i/25));
    }
    private static void punches(GS37ActivityEngine e) {
        rest(e,50);
        for (int r=0;r<3;r++) {
            for (int j=0;j<3;j++) sample(e,14,0,9.7);
            rest(e,50);
        }
    }
    private static void situps(GS37ActivityEngine e) {
        rest(e,50);
        for (int r=0;r<3;r++) {
            for (int j=0;j<40;j++) sample(e,9.7,0,0);
            rest(e,50);
        }
    }
    private static void bouts(GS37ActivityEngine e) {
        rest(e,50);
        for (int r=0;r<3;r++) {
            for (int j=0;j<20;j++) sample(e,0,0,9.7+3*Math.sin(2*Math.PI*j/20));
            rest(e,65);
        }
    }
    public static void main(String[] args) {
        GS37ActivityEngine e = new GS37ActivityEngine("2026-12-28",100);
        check(e.dailySteps()==100 && !e.isTraining(),"persisted daily, no auto workout");
        e.rollDay("2026-12-29");
        check(e.dailySteps()==0,"new day resets total");
        steps(e,2,1.7,10);
        int before = e.dailySteps();
        check(before>=18 && before<=20 && !e.isTraining(),"automatic walking only: "+before);
        check(e.start(GS37ActivityEngine.Mode.WALKING),"manual walk start");
        check(!e.start(GS37ActivityEngine.Mode.RUNNING),"one workout only");
        steps(e,2,1.7,10);
        check(e.count()>=18 && e.count()<=20,"walk count: "+e.count());
        check(e.dailySteps()-before==e.count(),"single daily increment");
        int last = e.count();
        e.stop();
        steps(e,2,1.7,10);
        check(e.count()==last && !e.isTraining() && e.dailySteps()>before+last,"stop workout only");
        check(e.start(GS37ActivityEngine.Mode.RUNNING) && e.count()==0,"fresh running session");
        before=e.dailySteps();
        steps(e,3.4,3.5,10);
        check(e.count()>=30 && e.count()<=34,"running cadence: "+e.count());
        check(e.dailySteps()-before==e.count(),"running counted once");
        last=e.count();
        e.rollDay("2026-12-30");
        check(e.isTraining() && e.count()==last && e.dailySteps()==0,"midnight retains workout");
        steps(e,3.4,3.5,10);
        check(e.dailySteps()==e.count()-last,"only postmidnight steps");
        e.stop();
        before=e.dailySteps();
        check(e.start(GS37ActivityEngine.Mode.PUNCHING),"punch start");
        rest(e,100);
        check(e.count()==0,"static no punches");
        punches(e);
        check(e.count()==3,"three isolated impulses: "+e.count());
        check(e.dailySteps()==before,"punches not steps");
        e.stop();
        check(e.start(GS37ActivityEngine.Mode.SIT_UP),"situp start");
        situps(e);
        check(e.count()==3,"three tilt cycles: "+e.count());
        check(e.dailySteps()==before,"situps not steps");
        e.stop();
        for (GS37ActivityEngine.Mode mode : new GS37ActivityEngine.Mode[]{
                GS37ActivityEngine.Mode.SQUAT, GS37ActivityEngine.Mode.PUSH_UP}) {
            check(e.start(mode),"manual "+mode);
            bouts(e);
            check(e.count()==3,"three motion bouts "+mode+": "+e.count());
            check(e.dailySteps()==before,"non-step daily exclusion");
            e.stop();
        }
        e.start(GS37ActivityEngine.Mode.PUNCHING);
        rest(e,50);
        for (int j=0;j<3;j++) sample(e,14,0,9.7);
        ns += 2_000_000_000L;
        rest(e,100);
        check(e.count()==0,"sample gap invalidates partial rep");
        e.stop();
        System.out.println("GS37ActivityEngine: "+checks+" assertions passed");
    }
}
