package com.musafirex.gs37.herolauncher;

import java.util.HashSet;
import java.util.Set;

public final class GS37RotaryModelTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        for (int n=0;n<=100;n++) {
            GS37RotaryModel menu=new GS37RotaryModel(n,-1);
            check(menu.selected()==(n==0?-1:n-1),"initial modulo");
            for(int turn=0;turn<Math.max(1,n);turn++) {
                Set<Integer> visible=new HashSet<>();
                for(int offset=-2;offset<=2;offset++) {
                    int index=menu.visibleAt(offset);
                    if(index<0) continue;
                    check(index<n && visible.add(index),"visible index unique and in range");
                }
                check(visible.size()==Math.min(5,n),"five visible maximum");
                check(menu.visibleAt(0)==menu.selected(),"selected at top");
                check(menu.visibleAt(3)==-1 && menu.visibleAt(-3)==-1,"black slot never selectable");
                int old=menu.selected();
                menu.rotate(1);
                check(menu.selected()==(n==0?-1:(old+1)%n),"next wraps");
                menu.rotate(-1);
                check(menu.selected()==old,"previous reverses");
                menu.rotate(1);
            }
            check(menu.selected()==(n==0?-1:n-1),"full cycle wraps");
        }
        GS37RotaryModel many=new GS37RotaryModel(49,0);
        many.rotate(-50);
        check(many.selected()==48,"multi step negative wraps");
        many.rotate(50);
        check(many.selected()==0,"multi step positive wraps");
        System.out.println("GS37RotaryModelTest: "+checks+" checks passed");
    }
}
