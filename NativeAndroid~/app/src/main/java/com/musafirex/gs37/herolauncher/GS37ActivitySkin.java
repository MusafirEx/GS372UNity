package com.musafirex.gs37.herolauncher;

/** Activity mode mapping and aspect-preserving overflow geometry. */
final class GS37ActivitySkin {
    static String asset(GS37ActivityEngine.Mode mode){
        switch(mode){
            case WALKING:return "walking.webp";
            case RUNNING:return "running.webp";
            case PUNCHING:return "punching.webp";
            case SIT_UP:return "sit-up.webp";
            case SQUAT:return "squat.webp";
            case PUSH_UP:return "push-up.webp";
            default:throw new IllegalArgumentException();
        }
    }
    static float coverScale(int w,int h,int iw,int ih){
        if(w<=0||h<=0||iw<=0||ih<=0)return 0;
        return Math.max(w/(float)iw,h/(float)ih);
    }
}
