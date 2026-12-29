package com.musafirex.gs37.herolauncher;

public final class GS37HeroProgressTest {
    private static int checks;
    private static void check(boolean condition) { checks++; if(!condition) throw new AssertionError("check "+checks); }
    public static void main(String[] args) {
        GS37HeroProgress h=new GS37HeroProgress(0);
        check(h.phase()==1 && h.energy()==0 && h.nextMilestone()==30);
        h.reward(29,0); check(h.phase()==1);
        h.reward(1,0); check(h.phase()==2 && h.energy()==30);
        h.reward(0,35); check(h.phase()==3 && h.energy()==100);
        h.reward(-2,-1); check(h.energy()==100);
        h.reward(150,0); check(h.phase()==4);
        h.reward(250,0); check(h.phase()==5);
        h.reward(500,0); check(h.phase()==6 && h.nextMilestone()==-1);
        check(new GS37HeroProgress(h.energy()).phase()==6);
        GS37HeroProgress other = new GS37HeroProgress(0);
        check(other.phase()==1 && h.phase()==6);
        GS37HeroProgress huge=new GS37HeroProgress(Long.MAX_VALUE-1);
        huge.reward(1000,1000); check(huge.energy()==Long.MAX_VALUE);
        try {new GS37HeroProgress(-1); throw new AssertionError("negative accepted");}
        catch(IllegalArgumentException expected){checks++;}
        System.out.println("GS37HeroProgress: "+checks+" assertions passed");
    }
}
