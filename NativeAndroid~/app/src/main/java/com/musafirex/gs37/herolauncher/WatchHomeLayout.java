package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Centered normalized safe zones. A round display uses its inscribed circular geometry. */
final class WatchHomeLayout extends ViewGroup {
    // clock, battery, date, sprite, status, apps. Fractions of the usable viewport.
    private static final float[][] ZONES = {
        {.25f,.075f,.75f,.205f}, {.25f,.205f,.75f,.275f},
        {.22f,.275f,.78f,.33f}, {.12f,.33f,.88f,.675f},
        {.15f,.675f,.85f,.825f}, {.30f,.84f,.70f,.925f}
    };
    private final boolean round;
    WatchHomeLayout(Context context, boolean round) { super(context); this.round=round; }
    private int areaWidth(int w,int h) { return round ? Math.min(w,h) : w; }
    private int areaHeight(int w,int h) { return round ? Math.min(w,h) : h; }
    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int w=MeasureSpec.getSize(widthSpec),h=MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w,h);
        int aw=areaWidth(w,h),ah=areaHeight(w,h);
        for (int i=0;i<getChildCount() && i<ZONES.length;i++) {
            float[] z=ZONES[i];
            int cw=Math.round(z[2]*aw)-Math.round(z[0]*aw);
            int ch=Math.round(z[3]*ah)-Math.round(z[1]*ah);
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw,MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(ch,MeasureSpec.EXACTLY));
        }
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        int w=r-l,h=b-t,aw=areaWidth(w,h),ah=areaHeight(w,h);
        int x=(w-aw)/2,y=(h-ah)/2;
        for(int i=0;i<getChildCount() && i<ZONES.length;i++) {
            float[] z=ZONES[i];
            getChildAt(i).layout(x+Math.round(z[0]*aw),y+Math.round(z[1]*ah),
                    x+Math.round(z[2]*aw),y+Math.round(z[3]*ah));
        }
    }
    @Override protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT);
    }
}
