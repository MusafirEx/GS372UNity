package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.view.View;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.ViewGroup;

/** Centered normalized safe zones. A round display uses its inscribed circular geometry. */
final class WatchHomeLayout extends ViewGroup {
    // clock, battery, date, sprite, hero name, status. No Apps button.
    private static final float[][] ZONES = {
        {.20f,.065f,.80f,.192f}, {.24f,.192f,.76f,.246f},
        {.15f,.246f,.85f,.300f}, {.07f,.300f,.93f,.768f},
        {.12f,.768f,.88f,.839f}, {.08f,.839f,.92f,.945f}
    };
    private final boolean round;
    private final Bitmap homeRing;
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF ringBounds = new RectF();
    private boolean ringRunning;
    private static final long FRAME_DELAY_MS = 66; // roughly 15 FPS; position is time-based
    private final Runnable ringFrame = () -> { if (canAnimateRing()) invalidate(); };

    WatchHomeLayout(Context context, boolean round, Bitmap homeRing) {
        super(context);
        this.round=round;
        this.homeRing=homeRing;
        setWillNotDraw(false);
    }

    void setRingRunning(boolean running) {
        ringRunning=running;
        removeCallbacks(ringFrame);
        if (running) invalidate();
    }

    private boolean canAnimateRing() {
        return ringRunning && homeRing != null && isAttachedToWindow() &&
                isShown() && getWindowVisibility() == VISIBLE && hasWindowFocus();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (homeRing == null || ringBounds.isEmpty()) return;
        int saved=canvas.save();
        canvas.rotate(GS37HomeRingMotion.angleAt(SystemClock.uptimeMillis()),
                ringBounds.centerX(), ringBounds.centerY());
        canvas.drawBitmap(homeRing, null, ringBounds, ringPaint);
        canvas.restoreToCount(saved);
        removeCallbacks(ringFrame);
        if (canAnimateRing()) postDelayed(ringFrame, FRAME_DELAY_MS);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && ringRunning) invalidate();
        else removeCallbacks(ringFrame);
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && ringRunning) invalidate();
        else removeCallbacks(ringFrame);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(ringFrame);
        super.onDetachedFromWindow();
    }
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
        // Keep the original square texture centered behind the sprite, not the
        // clock/status text. The background is transparent outside the ring.
        float centerX=w*.5f, centerY=y+ah*(ZONES[3][1]+ZONES[3][3])*.5f;
        float diameter=Math.min(aw*.86f, ah*(ZONES[3][3]-ZONES[3][1])*.98f);
        ringBounds.set(centerX-diameter/2, centerY-diameter/2,
                centerX+diameter/2, centerY+diameter/2);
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
