package com.power.powerarena;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.SystemClock;


/** Main-looper, single-channel playback; no capture, no network, no game interaction. */
final class SoundPlayback {
    private final Handler handler;
    private final SoundLibrary library;
    private MediaPlayer current;
    private int priority;
    private String queued="";private long queuedUntil;
    private boolean enabled=true;
    SoundPlayback(Handler handler,SoundLibrary library){this.handler=handler;this.library=library;}
    void enabled(boolean value){enabled=value;if(!value)stop();}
    void play(String event,boolean preview){
        if(!enabled&&!preview)return;
        int p=preview?200:SoundRouting.priority(event);
        if(current!=null&&p<priority){if(!preview&&priority==65&&p==60){queued=event;queuedUntil=SystemClock.elapsedRealtime()+5000;}return;}
        SoundLibrary.Clip clip=preview?library.preview(event):library.select(event);if(clip==null||!clip.file.isFile())return;
        float volume=library.volume(clip);if(volume<=0)return;
        stop();
        MediaPlayer player=new MediaPlayer();current=player;priority=p;
        try{
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(clip.file.getAbsolutePath());
            player.setOnPreparedListener(mp->{if(current==mp){mp.setVolume(volume,volume);mp.start();handler.postDelayed(timeout,15000);}});
            player.setOnCompletionListener(mp->{if(current==mp)finish();});
            player.setOnErrorListener((mp,w,e)->{if(current==mp)finish();return true;});
            player.prepareAsync();
        }catch(Exception e){stop();}
    }
    private final Runnable timeout=this::stop;
    private void finish(){String next=queued;long until=queuedUntil;stop();if(!next.isEmpty()&&SystemClock.elapsedRealtime()<=until)play(next,false);}
    void stop(){
        queued="";queuedUntil=0;
        handler.removeCallbacks(timeout);
        MediaPlayer old=current;current=null;priority=0;
        if(old!=null){try{old.release();}catch(Exception ignored){}}
    }
}
