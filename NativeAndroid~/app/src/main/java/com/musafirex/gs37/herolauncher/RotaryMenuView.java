package com.musafirex.gs37.herolauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import java.util.ArrayList;
import java.util.List;

/** Screen-shape independent circular menu. Fixed bottom logo slot never launches an item. */
final class RotaryMenuView extends View {
    static final class Entry {
        final String label;
        final Drawable icon;
        final Runnable action;
        Entry(String label, Drawable icon, Runnable action) {
            this.label = label; this.icon = icon; this.action = action;
        }
    }
    private final List<Entry> entries;
    private final GS37RotaryModel model;
    private final String title;
    private final GS37UiTheme theme;
    private final Paint texturePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF ringRect = new RectF(), logoRect = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop;
    private float cx, cy, size, ring, radius, downX, downY;
    private int previous, direction;
    private float progress = 1;
    private ValueAnimator animator;

    RotaryMenuView(Context context, GS37UiTheme theme, String title, List<Entry> entries, int initial) {
        super(context);
        this.theme = theme;
        this.title = title;
        this.entries = new ArrayList<>(entries);
        model = new GS37RotaryModel(entries.size(), initial);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setFocusable(true);
        setClickable(true);
        updateDescription();
    }
    private void updateDescription() {
        setContentDescription(title + (model.selected() < 0 ? ", no items" :
                ", " + entries.get(model.selected()).label + ", " + (model.selected()+1) + " of " + model.count()
                + ". Rotate crown or swipe; tap to open."));
    }
    int selected() { return model.selected(); }
    void rotate(int step) {
        if (model.count() < 2 || step == 0) return;
        stopAnimation();
        previous = model.selected();
        direction = step > 0 ? 1 : -1;
        model.rotate(step);
        if (model.count() > 5 && (step == 1 || step == -1)) {
            progress = 0;
            animator = ValueAnimator.ofFloat(0, 1);
            animator.setDuration(150);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> { progress = (float)a.getAnimatedValue(); invalidate(); });
            animator.start();
        }
        updateDescription();
        invalidate();
    }
    private void stopAnimation() {
        if (animator != null) { animator.cancel(); animator = null; }
        progress = 1;
    }
    @Override protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        cx = w / 2f; cy = h / 2f;
        size = Math.min(w, h);
        ring = size * .345f;
        radius = size * .09f;
        float extent = size * .38f;
        ringRect.set(cx-extent, cy-extent, cx+extent, cy+extent);
        float logoWidth = size*.26f;
        float logoHeight = theme.logo == null ? radius*2.2f :
                logoWidth*theme.logo.getHeight()/theme.logo.getWidth();
        logoRect.set(cx-logoWidth/2, y(3)-logoHeight/2, cx+logoWidth/2, y(3)+logoHeight/2);
    }
    private float x(float offset) { return cx + ring * (float)Math.sin(offset * Math.PI / 3); }
    private float y(float offset) { return cy - ring * (float)Math.cos(offset * Math.PI / 3); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (size <= 0) return;
        if (theme.ring != null) {
            // The logo is drawn on the original screen background. Do not show the
            // white track through the transparent pixels of the supplied logo.
            int saved = canvas.save();
            if (theme.logo != null) canvas.clipOutRect(logoRect);
            canvas.drawBitmap(theme.ring, null, ringRect, texturePaint);
            canvas.restoreToCount(saved);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(size * .006f);
            paint.setColor(0xff29475a);
            canvas.drawCircle(cx, cy, ring, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        int iconLayer = canvas.save();
        if (theme.logo != null) canvas.clipOutRect(logoRect);
        if (progress < 1 && model.count() > 5) {
            // Outgoing/incoming meet behind the fixed logo slot. Only five icons
            // occupy the visible arc: shrink/fade one before revealing the other.
            int first = direction > 0 ? -2 : -3;
            int last = direction > 0 ? 3 : 2;
            for (int offset = first; offset <= last; offset++) {
                boolean incoming = offset == direction * 3;
                boolean outgoing = offset == -direction * 2;
                float visibility = incoming ? Math.max(0, progress*2-1) :
                        outgoing ? Math.max(0, 1-progress*2) : 1;
                if (visibility > 0) drawIcon(canvas, model.indexAt(previous, offset),
                        offset-direction*progress, visibility);
            }
        } else {
            for (int offset = -2; offset <= 2; offset++) {
                int index = model.visibleAt(offset);
                if (index >= 0) drawIcon(canvas, index, offset, 1);
            }
        }
        canvas.restoreToCount(iconLayer);
        // Draw the fixed logo after the icons; it is never a selectable entry.
        if (theme.logo != null) {
            canvas.drawBitmap(theme.logo, null, logoRect, texturePaint);
        } else {
            // Usable fallback if asset decoding fails.
            paint.setColor(0xff000000);
            canvas.drawCircle(x(3), y(3), radius*1.10f, paint);
        }

        drawLabel(canvas, title, cy-size*.118f, size*.048f, size*.50f, 0xffc5dce1, true);
        String selected = model.selected() < 0 ? "No items" : entries.get(model.selected()).label;
        drawLabel(canvas, selected, cy+size*.025f, size*.078f, size*.52f, 0xffe8f5f4, true);
        if (model.count() > 0)
            drawLabel(canvas, (model.selected()+1)+" / "+model.count(), cy+size*.116f,
                    size*.044f, size*.46f, 0xff55c9cf, false);
    }

    private void drawIcon(Canvas canvas, int index, float offset, float visibility) {
        if (index < 0 || visibility <= 0) return;
        float x = x(offset), y = y(offset);
        float r = radius * (.70f + .30f * visibility);
        boolean selected = index == model.selected();
        paint.setColor(selected ? 0xff55c9cf : 0xff29475a);
        paint.setAlpha(Math.round(255*visibility));
        canvas.drawCircle(x, y, r, paint);
        paint.setColor(0xff173448);
        paint.setAlpha(Math.round(255*visibility));
        canvas.drawCircle(x, y, r-size*.009f, paint);
        Drawable icon = entries.get(index).icon;
        if (icon != null) {
            int half = Math.round(r*.7f);
            icon.setBounds(Math.round(x)-half, Math.round(y)-half,
                    Math.round(x)+half, Math.round(y)+half);
            icon.setAlpha(Math.round(255*visibility));
            icon.draw(canvas);
            icon.setAlpha(255);
        } else {
            String label = entries.get(index).label;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(r);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xffe8f5f4);
            paint.setAlpha(Math.round(255*visibility));
            canvas.drawText(label.isEmpty() ? "?" : label.substring(0, label.offsetByCodePoints(0, 1)),
                    x, y+r*.28f, paint);
        }
        paint.setAlpha(255);
    }
    private void drawLabel(Canvas canvas, String label, float baseline, float textSize,
                           float maxWidth, int color, boolean display) {
        paint.setTypeface(display ? theme.displayFont : Typeface.DEFAULT_BOLD);
        paint.setTextSize(textSize);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(color);
        // Preserve readable app names: shrink to 65% first, then ellipsize.
        float width = paint.measureText(label);
        if (width > maxWidth)
            paint.setTextSize(Math.max(textSize*.65f, textSize*maxWidth/width));
        if (paint.measureText(label) > maxWidth) {
            String suffix = "…";
            int end = label.length();
            while (end > 0 && paint.measureText(label.substring(0,end)+suffix) > maxWidth)
                end = label.offsetByCodePoints(end, -1);
            label = label.substring(0,end)+suffix;
        }
        paint.setShadowLayer(Math.max(1f, size*.008f), 0, 0, GS37UiTheme.SHADOW_COLOR);
        canvas.drawText(label, cx, baseline, paint);
        paint.clearShadowLayer();
    }
    @Override public boolean performClick() {
        super.performClick();
        if (model.selected() >= 0) entries.get(model.selected()).action.run();
        return true;
    }
    private boolean near(float px, float py, float x, float y, float r) {
        float dx=px-x, dy=py-y;
        return dx*dx+dy*dy <= r*r;
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX=event.getX(); downY=event.getY();
                stopAnimation(); invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                float dx=event.getX()-downX, dy=event.getY()-downY;
                if (Math.max(Math.abs(dx),Math.abs(dy)) > Math.max(slop,size*.055f)) {
                    rotate(Math.abs(dx)>Math.abs(dy) ? (dx<0?1:-1) : (dy<0?1:-1));
                    return true;
                }
                if (logoRect.contains(event.getX(),event.getY()) ||
                        near(event.getX(),event.getY(),x(3),y(3),radius*1.15f)) return true;
                for (int offset=-2;offset<=2;offset++) {
                    int index=model.visibleAt(offset);
                    if(index>=0 && near(event.getX(),event.getY(),x(offset),y(offset),radius*1.15f)) {
                        model.rotate(index-model.selected());
                        updateDescription();
                        invalidate();
                        performClick();
                        return true;
                    }
                }
                if (near(event.getX(),event.getY(),cx,cy,size*.23f)) performClick();
                return true;
            case MotionEvent.ACTION_CANCEL: return true;
            default: return true;
        }
    }
}
