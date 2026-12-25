package com.power.powerarena;

import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class ArenaClient {
    interface Listener { void update(ArenaState state, String status); }
    private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private ScheduledExecutorService worker;
    private volatile long generation;
    ArenaClient(Listener listener){this.listener=listener;}
    void start(String endpoint){
        stop();
        long g=generation;
        ScheduledExecutorService executor=Executors.newSingleThreadScheduledExecutor();
        worker=executor;
        listener.update(ArenaState.idle(),"CONNECTING");
        executor.execute(()->poll(executor,endpoint,g,0));
    }
    void stop(){
        generation++;
        if(worker!=null){worker.shutdownNow();worker=null;}
    }
    private void poll(ScheduledExecutorService exec,String endpoint,long g,int failures){
        if(g!=generation || exec.isShutdown()) return;
        int count;
        HttpURLConnection conn=null;
        try{
            conn=(HttpURLConnection)new URL(endpoint+"/api/v1/state").openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(1800); conn.setReadTimeout(1800);
            conn.setUseCaches(false); conn.setRequestProperty("Accept","application/json");
            if(conn.getResponseCode()!=200)throw new IllegalStateException("HTTP");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=conn.getInputStream()){
                byte[] b=new byte[2048]; int n;
                while((n=in.read(b))!=-1){
                    if(out.size()+n>65536)throw new IllegalStateException("Oversize");
                    out.write(b,0,n);
                }
            }
            ArenaState state=ArenaState.parse(new String(out.toByteArray(),StandardCharsets.UTF_8));
            deliver(g,state,"CONNECTED");
            count=0;
        }catch(Exception e){
            count=Math.min(failures+1,5);
            deliver(g,ArenaState.idle(),"RECONNECTING");
        }finally{if(conn!=null)conn.disconnect();}
        final int next=count;
        if(g==generation && !exec.isShutdown()){
            try{exec.schedule(()->poll(exec,endpoint,g,next),count==0?750:Math.min(8000,500L<<count),TimeUnit.MILLISECONDS);}
            catch(java.util.concurrent.RejectedExecutionException ignored){}
        }
    }
    private void deliver(long g,ArenaState state,String status){
        main.post(()->{if(g==generation)listener.update(state,status);});
    }
}
