package com.musafirex.gs37.herolauncher;
public final class GS37SpriteLayoutTest {
    public static void main(String[] args){
        int checks=0;
        for(int p=1;p<=6;p++)for(GS37SpriteLayout.State s:GS37SpriteLayout.State.values())for(int f:GS37SpriteLayout.frames(s,p)){
            if(!GS37SpriteLayout.available(p,f)||GS37SpriteLayout.x(f)+GS37SpriteLayout.CELL_W>GS37SpriteLayout.WIDTH||GS37SpriteLayout.y(f)+GS37SpriteLayout.CELL_H>GS37SpriteLayout.HEIGHT)throw new AssertionError("Bad frame");
            checks++;
        }
        System.out.println("GS37SpriteLayout: "+checks+" frame checks passed");
    }
}
