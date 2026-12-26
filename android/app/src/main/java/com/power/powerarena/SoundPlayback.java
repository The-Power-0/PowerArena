package com.power.powerarena;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import java.io.File;

/** Main-looper, single-channel playback; no capture, no network, no game interaction. */
final class SoundPlayback {
    private final Handler handler;
    private final SoundLibrary library;
    private MediaPlayer current;
    private int priority;
    private boolean enabled=true;
    SoundPlayback(Handler handler,SoundLibrary library){this.handler=handler;this.library=library;}
    void enabled(boolean value){enabled=value;if(!value)stop();}
    void play(String event,boolean preview){
        if(!enabled&&!preview)return;
        File f=library.file(event);if(f==null||!f.isFile())return;
        int p=preview?200:SoundEvents.priority(event);
        if(current!=null&&p<priority)return;
        stop();
        MediaPlayer player=new MediaPlayer();current=player;priority=p;
        try{
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(f.getAbsolutePath());
            player.setOnPreparedListener(mp->{if(current==mp){mp.setVolume(.75f,.75f);mp.start();handler.postDelayed(timeout,15000);}});
            player.setOnCompletionListener(mp->{if(current==mp)stop();});
            player.setOnErrorListener((mp,w,e)->{if(current==mp)stop();return true;});
            player.prepareAsync();
        }catch(Exception e){stop();}
    }
    private final Runnable timeout=this::stop;
    void stop(){
        handler.removeCallbacks(timeout);
        MediaPlayer old=current;current=null;priority=0;
        if(old!=null){try{old.release();}catch(Exception ignored){}}
    }
}
