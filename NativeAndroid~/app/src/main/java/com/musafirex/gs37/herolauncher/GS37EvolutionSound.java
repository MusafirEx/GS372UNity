package com.musafirex.gs37.herolauncher;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;

/** One-shot evolution notification owned by the service-side progression, never by the UI. */
final class GS37EvolutionSound {
    private SoundPool pool;
    private int sound;
    private boolean loaded;
    private int pending;
    GS37EvolutionSound(Context context){
        try{
            pool=new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            pool.setOnLoadCompleteListener((p,id,status)->{
                if(id!=sound||status!=0)return;
                loaded=true;
                int count=pending;pending=0;
                for(int i=0;i<count;i++)play();
            });
            try(AssetFileDescriptor fd=context.getAssets().openFd("audio/RECOVERY.ogg")){sound=pool.load(fd,1);}
        }catch(Exception ex){if(pool!=null)pool.release();pool=null;}
    }
    void play(){
        if(pool==null||sound==0)return;
        if(!loaded){pending=Math.min(5,pending+1);return;}
        pool.play(sound,1f,1f,1,0,1f);
    }
}
