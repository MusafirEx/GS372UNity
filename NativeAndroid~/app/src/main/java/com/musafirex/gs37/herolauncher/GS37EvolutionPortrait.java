package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;
import java.util.Locale;

/** Pans the provided tall portrait top to bottom over 3 seconds of visible time. */
final class GS37EvolutionPortrait extends View {
    private final Bitmap portrait;
    private final Runnable finished;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds=new RectF();
    private final int phase;
    private long since;
    private boolean active,done;
    GS37EvolutionPortrait(Context context,int phase,Runnable finished){
        super(context);this.phase=phase;this.finished=finished;
        Bitmap image=null;
        try(InputStream in=context.getAssets().open(String.format(Locale.ROOT,"hero/phase_%02d/portrait.png",phase))){
            image=BitmapFactory.decodeStream(in);
        }catch(Exception ignored){}
        portrait=image;
        setContentDescription("Evolution: "+GS37HeroProgress.nameOf(phase));
    }
    void setRunning(boolean value){
        active=value;if(!active)since=0;
        else invalidate();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(!hasFocus)since=0;else invalidate();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(visibility!=VISIBLE)since=0;else invalidate();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawColor(0xff000000);
        if(done||getWidth()<=0||getHeight()<=0)return;
        PowerManager pm=(PowerManager)getContext().getSystemService(Context.POWER_SERVICE);
        boolean visible=active&&hasWindowFocus()&&isShown()&&getWindowVisibility()==VISIBLE&&(pm==null||pm.isInteractive());
        if(!visible){since=0;return;}
        long now=SystemClock.uptimeMillis();if(since==0)since=now;
        float progress=Math.min(1f,(now-since)/3000f);
        if(portrait!=null){
            float w=getWidth(),h=portrait.getHeight()*w/portrait.getWidth();
            float top=h>getHeight()?-(h-getHeight())*progress:(getHeight()-h)/2f;
            bounds.set(0,top,w,top+h);canvas.drawBitmap(portrait,null,bounds,paint);
        }else{
            paint.setColor(0xffe8f5f4);paint.setTextSize(Math.max(14,getWidth()*.08f));paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("EVOLUTION",getWidth()/2f,getHeight()*.4f,paint);
            canvas.drawText(GS37HeroProgress.nameOf(phase),getWidth()/2f,getHeight()*.6f,paint);
        }
        if(progress<1f)postInvalidateOnAnimation();
        else{done=true;post(()->{
            if(active&&hasWindowFocus()&&isShown()&&(pm==null||pm.isInteractive()))finished.run();
            else{done=false;since=0;invalidate();}
        });}
    }
}
