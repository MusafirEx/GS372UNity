package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Read-only energy progress: total energy / next evolution milestone. */
final class HomeEnergyBar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private float fraction;
    private String label = "Energy unavailable";

    HomeEnergyBar(Context context) {
        super(context);
        setContentDescription(label);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
    }

    void setEnergy(long current, long target) {
        float fill = GS37HomeLayoutModel.energyFill(current, target);
        String nextLabel = target < 0 ? current + " energy (MAX)"
                : target == 0 ? "Energy unavailable" : current + "/" + target + " energy";
        if (fill == fraction && label.equals(nextLabel)) return;
        fraction = fill;
        label = nextLabel;
        setContentDescription(label);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth(), height = getHeight();
        if (width <= 2 || height <= 2) return;
        float border = Math.max(1f, height * .07f);
        float inset = border * .5f;
        track.set(inset, inset, width - inset, height - inset);
        float radius = track.height() * .28f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF173448);
        canvas.drawRoundRect(track, radius, radius, paint);
        if (fraction > 0f) {
            int saved = canvas.save();
            canvas.clipRect(track.left, track.top, track.left + track.width() * fraction, track.bottom);
            paint.setColor(0xFF55C9CF);
            canvas.drawRoundRect(track, radius, radius, paint);
            canvas.restoreToCount(saved);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(border);
        paint.setColor(0xFF9FBBC5);
        canvas.drawRoundRect(track, radius, radius, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFE8F5F4);
        paint.setTextSize(track.height() * .72f);
        float available = track.width() - 6f;
        float textWidth = paint.measureText(label);
        if (textWidth > available && available > 0f)
            paint.setTextSize(paint.getTextSize() * available / textWidth);
        Paint.FontMetrics fm = paint.getFontMetrics();
        paint.setShadowLayer(Math.max(1f, height * .08f), 0f, 0f, 0xFF071420);
        canvas.drawText(label, track.centerX(), track.centerY() - (fm.ascent + fm.descent) * .5f, paint);
        paint.clearShadowLayer();
    }
}
