package com.musafirex.gs37.herolauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Draw a centered cover image, clipping overflow instead of stretching. */
final class GS37CoverDrawable extends Drawable {
    private final Bitmap image;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF dest=new RectF();
    GS37CoverDrawable(Bitmap image){this.image=image;}
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();
        float scale=GS37ActivitySkin.coverScale(b.width(),b.height(),image.getWidth(),image.getHeight());
        if(scale<=0)return;
        float w=image.getWidth()*scale,h=image.getHeight()*scale;
        dest.set(b.exactCenterX()-w/2,b.exactCenterY()-h/2,b.exactCenterX()+w/2,b.exactCenterY()+h/2);
        int saved=canvas.save();canvas.clipRect(b);canvas.drawBitmap(image,null,dest,paint);canvas.restoreToCount(saved);
    }
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
