package com.musafirex.gs37.herolauncher;

/** The supplied 4x3 atlas uses 65x57 grid pitch and one-pixel separators. */
final class GS37SpriteLayout {
    enum State { IDLE,WALK,RUN,TRAINING,HAPPY,SLEEP,ATTACK }
    static final int WIDTH=260, HEIGHT=171, CELL_W=64, CELL_H=56;
    static final int[] BABY={0,1,2,8,9};
    static int x(int index){return (index%4)*65+1;}
    static int y(int index){return (index/4)*57+1;}
    static boolean available(int phase,int index){
        if(index<0||index>=12||phase<1||phase>6)return false;
        if(phase>=3)return true;
        for(int i:BABY)if(i==index)return true;
        return false;
    }
    static int[] frames(State state,int phase){
        switch(state){
            case WALK:return phase<=2?new int[]{2}:new int[]{2,3};
            case RUN:return phase<=2?new int[]{2}:new int[]{4,5};
            case TRAINING:return phase<=2?new int[]{0,1}:new int[]{6,7};
            case HAPPY:return new int[]{8};
            case SLEEP:return new int[]{9};
            case ATTACK:return phase<=2?new int[]{0,1}:new int[]{10,11};
            default:return new int[]{0,1};
        }
    }
}
