package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.hardware.Camera;
import android.graphics.ImageFormat;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Legacy camera is used deliberately for Android 8.1 vendor firmware. */
@SuppressWarnings("deprecation")
final class GS37QrPreview extends SurfaceView implements SurfaceHolder.Callback {
    interface Callback {void result(String text);void error(String message);}
    private final Callback callback;
    private final ExecutorService decoder=Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy=new AtomicBoolean();
    private Camera camera;
    private boolean active=true,closed,ready;
    private int width,height;
    GS37QrPreview(Context c,Callback callback){super(c);this.callback=callback;getHolder().addCallback(this);}
    void resume(){if(closed)return;active=true;if(ready)open();}
    void pause(){active=false;releaseCamera();}
    void close(){closed=true;pause();decoder.shutdownNow();getHolder().removeCallback(this);}
    @Override public void surfaceCreated(SurfaceHolder holder){ready=true;if(active)open();}
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int he){}
    @Override public void surfaceDestroyed(SurfaceHolder holder){ready=false;releaseCamera();}
    private void releaseCamera(){
        Camera old=camera;camera=null;
        if(old!=null){try{old.setPreviewCallback(null);old.stopPreview();}catch(RuntimeException ignored){}try{old.release();}catch(RuntimeException ignored){}}
    }
    private void open(){
        if(camera!=null||closed||!active||!getHolder().getSurface().isValid())return;
        try{
            int count=Camera.getNumberOfCameras();if(count==0)throw new IllegalStateException("No camera");
            int id=0;Camera.CameraInfo info=new Camera.CameraInfo();
            for(int i=0;i<count;i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
            Camera.getCameraInfo(id,info);camera=Camera.open(id);
            Camera.Parameters params=camera.getParameters();
            Camera.Size chosen=params.getPreviewSize();
            if(params.getSupportedPreviewSizes()!=null)for(Camera.Size s:params.getSupportedPreviewSizes()){
                if(Math.abs(s.width*s.height-307200)<Math.abs(chosen.width*chosen.height-307200))chosen=s;
            }
            params.setPreviewSize(chosen.width,chosen.height);params.setPreviewFormat(ImageFormat.NV21);
            if(params.getSupportedFocusModes()!=null&&params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);
            Camera.Size actual=camera.getParameters().getPreviewSize();width=actual.width;height=actual.height;
            camera.setDisplayOrientation(info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(360-info.orientation)%360:info.orientation);
            camera.setPreviewDisplay(getHolder());camera.setPreviewCallback((bytes,cam)->decode(bytes));camera.startPreview();
        }catch(Exception ex){releaseCamera();callback.error("Camera unavailable: "+ex.getClass().getSimpleName());}
    }
    private void decode(byte[] bytes){
        if(closed||!active||bytes==null||width<=0||height<=0||bytes.length<width*height||!busy.compareAndSet(false,true))return;
        final int w=width,h=height;
        byte[] y=Arrays.copyOf(bytes,w*h);
        try{decoder.execute(()->{
            try{
                PlanarYUVLuminanceSource source=new PlanarYUVLuminanceSource(y,w,h,0,0,w,h,false);
                String text=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
                post(()->{if(active&&!closed)callback.result(text);});
            }catch(Exception ignored){}finally{busy.set(false);}
        });}catch(RuntimeException ex){busy.set(false);}
    }
}
