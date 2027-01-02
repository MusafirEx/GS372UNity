package com.musafirex.gs37.herolauncher;

public final class GS37HeroProgressTest {
    private static int checks;
    private static void check(boolean c){checks++;if(!c)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        long[] targets={500,1000,2000,3500,5000};
        GS37HeroProgress h=new GS37HeroProgress(0);
        long total=0;
        check(h.phase()==1&&h.energy()==0&&h.pendingPortrait()==0);
        for(int i=0;i<targets.length;i++){
            check(h.phase()==i+1&&h.nextMilestone()==targets[i]&&h.energy()==0);
            // Confirm both step (1 Energy) and repetition (2 Energy) rewards.
            h.reward(1,(int)(targets[i]/2-1));
            check(h.phase()==i+1&&h.energy()==targets[i]-1);
            h.reward(1,0);
            check(h.phase()==i+2&&h.energy()==0);
            check(h.pendingPortrait()==2);
            total+=targets[i];
        }
        check(total==12000&&h.phase()==6&&h.nextMilestone()==-1&&h.energy()==0);
        h.reward(Integer.MAX_VALUE,Integer.MAX_VALUE);check(h.phase()==6&&h.energy()==0);
        GS37HeroProgress restored=new GS37HeroProgress(h.phase(),h.energy(),h.pendingMask());
        for(int phase=2;phase<=6;phase++){
            check(restored.pendingPortrait()==phase&&restored.completePortrait(phase));
            check(!restored.completePortrait(phase));
        }
        check(restored.pendingPortrait()==0);
        GS37HeroProgress overflow=new GS37HeroProgress(3,1999,0);
        overflow.reward(10,0);check(overflow.phase()==4&&overflow.energy()==0);
        overflow.reward(-1,-1);check(overflow.energy()==0);
        // Existing v0.1.15 saves preserve phase, absolute Energy and portrait queue.
        int[] previousTargets={30,100,250,500,5000};
        for(int phase=1;phase<=5;phase++){
            long retained=previousTargets[phase-1]-1;
            int mask=phase==1?0:1<<phase;
            GS37HeroProgress prior=new GS37HeroProgress(phase,retained,mask);
            check(prior.phase()==phase&&prior.energy()==retained&&prior.pendingMask()==mask);
            check(prior.nextMilestone()==targets[phase-1]);
        }
        GS37HeroProgress old=new GS37HeroProgress(118);
        check(old.phase()==3&&old.energy()==18&&old.pendingPortrait()==0&&old.nextMilestone()==2000);
        check(new GS37HeroProgress(1000).phase()==6&&new GS37HeroProgress(1000).energy()==0);
        check(new GS37HeroProgress(0).phase()==1);
        try{new GS37HeroProgress(3,2000,0);throw new AssertionError("invalid energy");}catch(IllegalArgumentException expected){checks++;}
        try{new GS37HeroProgress(2,0,1<<4);throw new AssertionError("future pending");}catch(IllegalArgumentException expected){checks++;}
        try{new GS37HeroProgress(-1);throw new AssertionError("negative");}catch(IllegalArgumentException expected){checks++;}
        System.out.println("GS37HeroProgress: "+checks+" assertions passed");
    }
}
