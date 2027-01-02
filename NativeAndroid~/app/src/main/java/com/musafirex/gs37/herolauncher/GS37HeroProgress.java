package com.musafirex.gs37.herolauncher;

/** Energy is local to the current phase. Evolution consumes the phase requirement. */
final class GS37HeroProgress {
    private static final String[] NAMES = {"Yolkmon","Fluffymon","Pteromon","Galemon","GrandGalemon","Zephagamon"};
    private static final long[] TARGET = {500,1000,2000,3500,5000,-1};
    private static final long[] OLD = {0,30,100,250,500,1000};
    private int phase, pendingMask;
    private long energy;

    GS37HeroProgress(long legacyTotal) { // migrate old cumulative save without replaying evolution
        if(legacyTotal<0)throw new IllegalArgumentException("negative energy");
        phase=1;
        for(int i=1;i<OLD.length;i++)if(legacyTotal>=OLD[i])phase=i+1;
        energy=phase==6?0:Math.min(TARGET[phase-1]-1,legacyTotal-OLD[phase-1]);
    }
    GS37HeroProgress(int phase,long energy,int pendingMask) {
        if(phase<1||phase>6||energy<0||(phase==6?energy!=0:energy>=TARGET[phase-1])
                ||(pendingMask & ~(((1<<(phase+1))-1)&0x7c))!=0)
            throw new IllegalArgumentException("invalid hero progress");
        this.phase=phase;this.energy=energy;this.pendingMask=pendingMask;
    }
    long energy(){return energy;}
    int phase(){return phase;}
    String name(){return NAMES[phase-1];}
    static String nameOf(int phase){return NAMES[phase-1];}
    long nextMilestone(){return TARGET[phase-1];}
    int pendingMask(){return pendingMask;}
    int pendingPortrait(){
        for(int p=2;p<=phase;p++)if((pendingMask&(1<<p))!=0)return p;
        return 0;
    }
    boolean completePortrait(int phase){
        if(phase<2||phase>6||(pendingMask&(1<<phase))==0)return false;
        pendingMask&=~(1<<phase);return true;
    }
    void reward(int steps,int reps){
        if(phase==6)return;
        long added=(long)Math.max(0,steps)+2L*Math.max(0,reps);
        if(added>=nextMilestone()-energy){
            phase++;energy=0;pendingMask|=1<<phase; // discard overflow: every new phase starts at zero
        }else energy+=added;
    }
}
