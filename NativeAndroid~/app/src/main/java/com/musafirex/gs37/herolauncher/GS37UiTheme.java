package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import java.io.InputStream;

/** One shared, downsampled skin per activity; the hero pack/save remains independent. */
final class GS37UiTheme {
    static final int BASE_COLOR = 0xff0b1827;
    static final int SHADOW_COLOR = 0xff071019;
    final Typeface displayFont;
    final Bitmap ring, logo;
    // Back-to-front: 3 (+6°/s), 2 (-8°/s), 1 (+4°/s).
    final Bitmap[] homeRings;
    private final Bitmap[] homeBackgrounds;
    private final Bitmap drawer;
    private final Bitmap[] activityBackgrounds = new Bitmap[GS37ActivityEngine.Mode.values().length];

    GS37UiTheme(Context context) {
        Typeface font;
        try {
            // Airstrike covers common clock punctuation, letters and digits.
            // Android sans-serif supplies other glyphs and international labels.
            font = new Typeface.Builder(context.getAssets(), "ui/airstrike.ttf")
                    .setFallback("sans-serif").build();
            if (font == null) font = Typeface.DEFAULT_BOLD;
        } catch (RuntimeException ex) {
            font = Typeface.DEFAULT_BOLD;
        }
        displayFont = font;
        homeRings = new Bitmap[] {
            bitmap(context, "home/rotary-3.webp", 2),
            bitmap(context, "home/rotary-2.webp", 2),
            bitmap(context, "home/rotary-1.webp", 2)
        };
        homeBackgrounds = new Bitmap[] {
            bitmap(context, "home/background-1.webp", 1),
            bitmap(context, "home/background-2.webp", 1),
            bitmap(context, "home/background-3.webp", 1)
        };
        drawer = bitmap(context, "drawer.webp", 1);
        for (GS37ActivityEngine.Mode mode : GS37ActivityEngine.Mode.values())
            activityBackgrounds[mode.ordinal()] = bitmap(context, "activity/" + GS37ActivitySkin.asset(mode), 1);
        ring = bitmap(context, "rotary-ring.webp", 2); // 1024 -> 512 px on the watch
        logo = bitmap(context, "rotary-logo.webp", 1);
    }

    private static Bitmap bitmap(Context context, String name, int sample) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inScaled = false;
        try (InputStream input = context.getAssets().open("ui/" + name)) {
            return BitmapFactory.decodeStream(input, null, options);
        } catch (Exception ignored) {
            return null;
        }
    }

    Drawable drawerBackground(Context context) { return background(context, drawer); }

    Drawable activityBackground(GS37ActivityEngine.Mode mode) {
        Bitmap image=activityBackgrounds[mode.ordinal()];
        return image==null?new ColorDrawable(BASE_COLOR):new GS37CoverDrawable(image);
    }

    Bitmap homeBackground(int index) {
        return homeBackgrounds[GS37HomeRingMotion.backgroundIndex(index)];
    }

    Drawable homeBackgroundIcon(Context context, int index) {
        Bitmap image = homeBackground(index);
        return image == null ? null : background(context, image);
    }

    private Drawable background(Context context, Bitmap bitmap) {
        if (bitmap == null) return new ColorDrawable(BASE_COLOR);
        BitmapDrawable drawable = new BitmapDrawable(context.getResources(), bitmap);
        drawable.setGravity(Gravity.FILL);
        drawable.setFilterBitmap(true);
        return drawable;
    }
}
