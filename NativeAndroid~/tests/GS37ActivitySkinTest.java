package com.musafirex.gs37.herolauncher;
import java.util.HashSet;
import java.util.Set;
public final class GS37ActivitySkinTest {
    public static void main(String[] args){
        Set<String> paths=new HashSet<>();
        for(GS37ActivityEngine.Mode mode:GS37ActivityEngine.Mode.values()){
            if(!paths.add(GS37ActivitySkin.asset(mode)))throw new AssertionError("Duplicate background");
        }
        if(paths.size()!=6)throw new AssertionError("Six backgrounds required");
        for(int[] dim:new int[][]{{240,282,144,144},{240,282,190,152},{282,240,144,144}}){
            float s=GS37ActivitySkin.coverScale(dim[0],dim[1],dim[2],dim[3]);
            if(dim[2]*s<dim[0]-.001 || dim[3]*s<dim[1]-.001)throw new AssertionError("Cover must fill viewport");
            if(Math.abs(dim[2]*s-dim[0])>.001 && Math.abs(dim[3]*s-dim[1])>.001)throw new AssertionError("One axis must fit exactly");
        }
        System.out.println("GS37ActivitySkinTest passed: unique six-mode mapping and 3 cover geometries");
    }
}
