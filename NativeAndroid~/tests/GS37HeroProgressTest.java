package com.musafirex.gs37.herolauncher;
public final class GS37HeroProgressTest {
    private static int checks;
    private static void check(boolean c){checks++;if(!c)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        GS37HeroProgress h=new GS37HeroProgress(0);
        check(h.phase()==1&&h.energy()==0&&h.nextMilestone()==30&&h.pendingPortrait()==0);
        h.reward(29,0);check(h.phase()==1&&h.energy()==29);
        h.reward(1,0);check(h.phase()==2&&h.energy()==0&&h.nextMilestone()==100&&h.pendingPortrait()==2);
        h.reward(0,50);check(h.phase()==3&&h.energy()==0&&h.pendingPortrait()==2);
        check(h.completePortrait(2)&&h.pendingPortrait()==3);
        check(!h.completePortrait(2));
        h.reward(249,0);check(h.phase()==3&&h.energy()==249);
        h.reward(10,0);check(h.phase()==4&&h.energy()==0);
        h.reward(500,0);check(h.phase()==5&&h.nextMilestone()==5000&&h.energy()==0);
        h.reward(4999,0);check(h.phase()==5&&h.energy()==4999);
        h.reward(1,0);check(h.phase()==6&&h.nextMilestone()==-1&&h.energy()==0);
        h.reward(Integer.MAX_VALUE,Integer.MAX_VALUE);check(h.phase()==6&&h.energy()==0);
        GS37HeroProgress restored=new GS37HeroProgress(h.phase(),h.energy(),h.pendingMask());
        check(restored.pendingPortrait()==3&&restored.completePortrait(3)&&restored.pendingPortrait()==4);
        check(restored.completePortrait(4)&&restored.completePortrait(5)&&restored.completePortrait(6)&&restored.pendingPortrait()==0);
        GS37HeroProgress old=new GS37HeroProgress(118);
        check(old.phase()==3&&old.energy()==18&&old.pendingPortrait()==0&&old.nextMilestone()==250);
        check(new GS37HeroProgress(1000).phase()==6&&new GS37HeroProgress(1000).energy()==0);
        check(new GS37HeroProgress(0).phase()==1);
        try{new GS37HeroProgress(3,250,0);throw new AssertionError("invalid energy");}catch(IllegalArgumentException expected){checks++;}
        try{new GS37HeroProgress(2,0,1<<4);throw new AssertionError("future pending");}catch(IllegalArgumentException expected){checks++;}
        try{new GS37HeroProgress(-1);throw new AssertionError("negative");}catch(IllegalArgumentException expected){checks++;}
        System.out.println("GS37HeroProgress: "+checks+" assertions passed");
    }
}
