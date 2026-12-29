package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Lightweight idle renderer. Replacing hero/idle_000.png, etc. needs no engine. */
final class HeroView extends View {
    private final Paint paint = new Paint();
    private final RectF dest = new RectF();
    private final List<Bitmap> frames = new ArrayList<>();
    private boolean running;
    private int phase = 1;
    void setPhase(int value) {
        int next = Math.max(1, Math.min(6, value));
        if (next != phase) { phase = next; loadFrames(); invalidate(); }
    }
    private long waveUntil;
    private static final int INTERVAL_MS = 250; // lightweight two-frame idle animation

    HeroView(Context context) {
        super(context);
        setContentDescription("Hero, tap to greet");
        setFocusable(true);
        loadFrames();
    }

    private void loadFrames() {
        // Decode only the selected phase from this build pack. Retire old phase bitmaps.
        for (Bitmap frame : frames) frame.recycle();
        frames.clear();
        try {
            String folder = String.format(java.util.Locale.ROOT, "hero/phase_%02d", phase);
            String[] names = getContext().getAssets().list(folder);
            if (names == null || names.length == 0) {
                folder = "hero"; // optional original generic fallback
                names = getContext().getAssets().list(folder);
            }
            if (names == null) return;
            Arrays.sort(names);
            for (String name : names) {
                if (frames.size() >= 24 || !name.matches("idle_[0-9]+\\.png")) continue;
                String path = folder + "/" + name;
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream input = getContext().getAssets().open(path)) {
                    BitmapFactory.decodeStream(input, null, bounds);
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) continue;
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 256)
                    options.inSampleSize *= 2;
                try (InputStream input = getContext().getAssets().open(path)) {
                    Bitmap frame = BitmapFactory.decodeStream(input, null, options);
                    if (frame != null) frames.add(frame);
                }
            }
        } catch (Exception ignored) {
            // Built-in original placeholder remains usable without any external assets.
        }
    }

    void setRunning(boolean active) {
        running = active;
        if (active) invalidate();
    }

    void greet() {
        waveUntil = SystemClock.uptimeMillis() + 700;
        invalidate();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && running) invalidate();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && running) invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();
        float scale = Math.min(getWidth() / 160f, getHeight() / 150f);
        if (scale <= 0) return;
        canvas.save();
        canvas.translate((getWidth() - 160 * scale) / 2, (getHeight() - 150 * scale) / 2);
        canvas.scale(scale, scale);
        paint.setAntiAlias(true);
        paint.setColor(0xFF173448);
        canvas.drawOval(37, 125, 123, 139, paint);
        if (!frames.isEmpty()) {
            Bitmap frame = frames.get((int)((now / INTERVAL_MS) % frames.size()));
            float fit = Math.min(128f / frame.getWidth(), 128f / frame.getHeight());
            float w = frame.getWidth() * fit, h = frame.getHeight() * fit;
            dest.set(80 - w / 2, 134 - h, 80 + w / 2, 134);
            paint.setFilterBitmap(false); // preserve pixel-art edges
            canvas.drawBitmap(frame, null, dest, paint);
        } else {
            float bob = (float)Math.sin(now / 360.0) * 2.5f;
            canvas.translate(0, bob);
            drawPlaceholder(canvas, now < waveUntil);
        }
        canvas.restore();
        if (running && isShown() && getWindowVisibility() == VISIBLE && hasWindowFocus())
            postInvalidateDelayed(INTERVAL_MS);
    }

    private void rectangle(Canvas c, int color, float l, float t, float r, float b) {
        paint.setColor(color);
        c.drawRect(l, t, r, b, paint);
    }

    private void drawPlaceholder(Canvas c, boolean greeting) {
        // Original simple geometric scout character; intentionally a replaceable design placeholder.
        paint.setAntiAlias(false);
        int outline = 0xFF091522;
        int[] colors = {0xFF465F73, 0xFF258B9D, 0xFF2586C8, 0xFF695DC2, 0xFFBA7630, 0xFFBB9A31};
        int teal = colors[phase-1], light = 0xFFDDFFF2;
        rectangle(c, outline, 47, 20, 113, 75);
        rectangle(c, teal, 51, 24, 109, 70);
        rectangle(c, light, 61, 28, 99, 37);
        rectangle(c, outline, 57, 40, 103, 61);
        rectangle(c, light, 63, 45, 75, 50);
        rectangle(c, light, 85, 45, 97, 50);
        rectangle(c, outline, 58, 72, 102, 113);
        rectangle(c, teal, 62, 76, 98, 109);
        rectangle(c, light, 73, 82, 87, 96);
        rectangle(c, outline, 42, 78, 57, 106);
        rectangle(c, teal, 46, 82, 54, 102);
        if (greeting) {
            rectangle(c, outline, 103, 59, 119, 86);
            rectangle(c, teal, 107, 63, 115, 82);
        } else {
            rectangle(c, outline, 103, 78, 119, 106);
            rectangle(c, teal, 107, 82, 115, 102);
        }
        rectangle(c, outline, 58, 110, 77, 132);
        rectangle(c, teal, 62, 113, 73, 127);
        rectangle(c, outline, 83, 110, 102, 132);
        rectangle(c, teal, 87, 113, 98, 127);
    }
}
