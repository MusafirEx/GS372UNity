package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;
import java.util.Locale;

/** Draws exact source frames without regenerating missing cells. */
final class HeroView extends View {
    private final Paint paint=new Paint();
    private final RectF dest=new RectF();
    private final Rect src=new Rect();
    private Bitmap atlas;
    private int phase=1;
    private boolean running;
    private GS37SpriteLayout.State state=GS37SpriteLayout.State.IDLE;
    private long happyUntil, stateStart=SystemClock.uptimeMillis();
    private static final long INTERVAL_MS=250;
    HeroView(Context c){super(c);setContentDescription("Hero, tap to greet");setFocusable(true);loadAtlas();}
    void setPhase(int next){
        next=Math.max(1,Math.min(6,next));
        if(next!=phase){phase=next;loadAtlas();invalidate();}
    }
    void setState(GS37SpriteLayout.State next){
        if(next!=state){state=next;stateStart=SystemClock.uptimeMillis();invalidate();}
    }
    private void loadAtlas(){
        if(atlas!=null){atlas.recycle();atlas=null;}
        try(InputStream in=getContext().getAssets().open(String.format(Locale.ROOT,"hero/phase_%02d/sheet.png",phase))){
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inScaled=false;
            Bitmap image=BitmapFactory.decodeStream(in,null,opts);
            if(image!=null&&image.getWidth()==GS37SpriteLayout.WIDTH&&image.getHeight()==GS37SpriteLayout.HEIGHT)atlas=image;
            else if(image!=null)image.recycle();
        }catch(Exception ignored){}
    }
    void setRunning(boolean active){running=active;if(active)invalidate();}
    void greet(){happyUntil=SystemClock.uptimeMillis()+900;invalidate();}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&running)invalidate();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE&&running)invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(getWidth()<=0||getHeight()<=0)return;
        long now=SystemClock.uptimeMillis();
        GS37SpriteLayout.State displayed=now<happyUntil?GS37SpriteLayout.State.HAPPY:state;
        int[] frames=GS37SpriteLayout.frames(displayed,phase);
        int frame=frames[(int)((Math.max(0,now-stateStart)/INTERVAL_MS)%frames.length)];
        if(!GS37SpriteLayout.available(phase,frame))frame=0;
        float scale=Math.min(getWidth()*.83f/GS37SpriteLayout.CELL_W,getHeight()*.95f/GS37SpriteLayout.CELL_H);
        float w=GS37SpriteLayout.CELL_W*scale,h=GS37SpriteLayout.CELL_H*scale;
        dest.set((getWidth()-w)/2f,(getHeight()-h)/2f,(getWidth()+w)/2f,(getHeight()+h)/2f);
        if(atlas!=null){
            int x=GS37SpriteLayout.x(frame),y=GS37SpriteLayout.y(frame);
            src.set(x,y,x+GS37SpriteLayout.CELL_W,y+GS37SpriteLayout.CELL_H);
            paint.setFilterBitmap(false);c.drawBitmap(atlas,src,dest,paint);
        }else{
            paint.setColor(0xff55c9cf);paint.setTextSize(Math.max(10,getHeight()*.10f));paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(GS37HeroProgress.nameOf(phase),getWidth()/2f,getHeight()/2f,paint);
        }
        if(running&&isShown()&&getWindowVisibility()==VISIBLE&&hasWindowFocus())postInvalidateDelayed(INTERVAL_MS);
    }
}
