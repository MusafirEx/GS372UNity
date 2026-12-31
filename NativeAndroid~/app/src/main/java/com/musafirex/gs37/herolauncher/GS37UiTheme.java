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
    private final Bitmap home, drawer, settings;

    GS37UiTheme(Context context) {
        Typeface font;
        try {
            // BIGMACCA contains letters, digits, period and comma only. Android's
            // sans-serif fallback supplies punctuation and international app labels.
            font = new Typeface.Builder(context.getAssets(), "ui/bigmacca.ttf")
                    .setFallback("sans-serif").build();
            if (font == null) font = Typeface.DEFAULT_BOLD;
        } catch (RuntimeException ex) {
            font = Typeface.DEFAULT_BOLD;
        }
        displayFont = font;
        home = bitmap(context, "home.webp", 1);
        drawer = bitmap(context, "drawer.webp", 1);
        settings = bitmap(context, "settings.webp", 1);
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

    Drawable homeBackground(Context context) { return background(context, home); }
    Drawable drawerBackground(Context context) { return background(context, drawer); }
    Drawable settingsBackground(Context context) { return background(context, settings); }

    private Drawable background(Context context, Bitmap bitmap) {
        if (bitmap == null) return new ColorDrawable(BASE_COLOR);
        BitmapDrawable drawable = new BitmapDrawable(context.getResources(), bitmap);
        drawable.setGravity(Gravity.FILL);
        drawable.setFilterBitmap(true);
        return drawable;
    }
}
