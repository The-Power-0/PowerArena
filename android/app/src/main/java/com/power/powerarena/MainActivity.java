package com.power.powerarena;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ArenaView arena;
    private DirectServer server;
    private DirectConfig config;
    private SoundLibrary soundLibrary;
    private SoundPlayback soundPlayback;
    private SharedPreferences prefs;
    private String ip="", setupKey="";
    private boolean demo, lowPower, showingSettings, resumed, testing, diagnostics;
    private String fpsProfile="Auto";
    private int intensity=1;
    private int sceneIndex=3;
    private TextView info;
    private long nextNetworkCheck;
    private final Runnable demoTick=new Runnable(){
        public void run(){
            if(resumed && demo && !showingSettings){
                sceneIndex=(sceneIndex+1)%ArenaState.DEMO_SCENES.length;arena.update(ArenaState.demo(sceneIndex),"DEMO");
                handler.postDelayed(this,6500);
            }
        }
    };
    // Receiver threads schedule at most one pending UI delivery. Bursts coalesce to
    // the newest state; round history is recorded at ingress, not by the renderer.
    private final AtomicBoolean deliveryPending=new AtomicBoolean();
    private final Runnable delivery=()->{deliveryPending.set(false);renderCurrent();};
    private void requestDelivery(){if(deliveryPending.compareAndSet(false,true))handler.post(delivery);}
    private void renderCurrent(){
        if(!resumed)return;
        if(showingSettings){updateInfo();return;}
        if(demo)return;
        if(server==null)arena.update(ArenaState.idle(),"NO LAN");
        else if(!"LISTENING".equals(server.status))arena.update(ArenaState.idle(),server.status);
        else if(testing)arena.update(server.testScene.snapshot(),"TEST MODE");
        else {ArenaState state=server.engine.snapshot();arena.update(state,state.scene.equals("stale_score")?"SCORE DATA PAUSED":server.engine.receiving(0)?"CONNECTED":"WAITING FOR CS2");}
    }
    private final Runnable liveTick=new Runnable(){
        public void run(){
            if(!resumed)return;
            long now=SystemClock.elapsedRealtime();
            if(now>=nextNetworkCheck){nextNetworkCheck=now+5000;ensureServer();}
            // Expiry/reconnect watchdog only; accepted packets deliver immediately.
            renderCurrent();
            handler.postDelayed(this,1000);
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs=getSharedPreferences("arena",MODE_PRIVATE);
        try{
            soundLibrary=new SoundLibrary(new java.io.File(getFilesDir(),"sound-studio-v2"));
            soundPlayback=new SoundPlayback(handler,soundLibrary);
            soundPlayback.enabled(prefs.getBoolean("sound_enabled",true));
        }catch(java.io.IOException e){android.util.Log.w("PowerArena","Sound storage unavailable");}
        lowPower=prefs.getBoolean("low_power",false);
        fpsProfile=prefs.getString("fps_profile",lowPower?"20":"Auto");
        intensity=prefs.getInt("intensity",1);diagnostics=prefs.getBoolean("diagnostics",false);
        demo=prefs.getBoolean("demo",false);
        config=loadConfig();
        arena=new ArenaView(this);
        if(config==null&&!demo)settings();else display();
    }
    private DirectConfig loadConfig(){
        try{return new DirectConfig(
            new String[]{prefs.getString("direct_name0","Player One"),prefs.getString("direct_name1","Player Two")},
            new String[]{prefs.getString("direct_id0",""),prefs.getString("direct_id1","")},
            new String[]{prefs.getString("direct_token0",""),prefs.getString("direct_token1","")},
            prefs.getBoolean("direct_shared",false));}
        catch(IllegalArgumentException e){return null;}
    }
    private void saveConfig(DirectConfig cfg){
        SharedPreferences.Editor edit=prefs.edit();
        for(int i=0;i<2;i++)edit.putString("direct_name"+i,cfg.names[i]).putString("direct_id"+i,cfg.ids[i]).putString("direct_token"+i,cfg.tokens[i]);
        edit.putBoolean("direct_shared",cfg.shared).putBoolean("low_power",lowPower).putBoolean("demo",demo).apply();
    }
    private void immersive(){
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    private void closeServer(){if(soundPlayback!=null)soundPlayback.stop();if(server!=null){server.close();server=null;}}
    private void ensureServer(){
        if(!resumed||config==null||demo&&!showingSettings){closeServer();return;}
        String current=DirectServer.lanIp();
        if(!current.equals(ip)){closeServer();ip=current;}
        if(server!=null&&("LISTENER ERROR".equals(server.status)||server.testing!=testing))closeServer();
        if(server==null&&!ip.isEmpty()){
            server=new DirectServer(config,ip,DirectConfig.PORT,SystemClock::elapsedRealtime,testing);
            DirectServer source=server;
            if(soundLibrary!=null)server.sound(soundLibrary,
                event->handler.post(()->{if(server==source&&resumed&&!showingSettings&&!testing&&!demo)soundPlayback.play(event,false);}),
                event->handler.post(()->{if(server==source&&resumed&&showingSettings)soundPlayback.play(event,true);}));
            server.setup(showingSettings?setupKey:"");server.onChange(this::requestDelivery);server.start();
        }else if(server!=null)server.setup(showingSettings?setupKey:"");
    }
    private void refresh(){
        handler.removeCallbacks(liveTick);handler.removeCallbacks(demoTick);handler.removeCallbacks(delivery);deliveryPending.set(false);
        if(!resumed)return;
        nextNetworkCheck=0;ensureServer();handler.post(liveTick);
        arena.configure(fpsProfile,intensity,diagnostics,demo,testing);arena.running(!showingSettings);
        if(!showingSettings&&demo){arena.update(ArenaState.demo(sceneIndex),"DEMO");handler.postDelayed(demoTick,6500);}
    }
    private void display(){
        showingSettings=false;setupKey="";info=null;if(soundPlayback!=null)soundPlayback.stop();
        if(server!=null)server.setup("");
        if(arena.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)arena.getParent()).removeView(arena);
        setContentView(arena);arena.requestFocus();immersive();refresh();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int sp){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(0xffe7effb);return t;
    }
    private Button button(String title){Button b=new Button(this);b.setText(title);b.setAllCaps(false);return b;}
    private EditText field(String value,String hint,boolean numeric){
        EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);e.setHint(hint);
        e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT);return e;
    }
    private void settings(){
        testing=false;showingSettings=true;if(soundPlayback!=null)soundPlayback.stop();setupKey=DirectConfig.random(16);arena.running(false);immersive();
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(36),dp(18),dp(36),dp(24));root.setBackgroundColor(0xff0b1424);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root);
        ImageView brand=new ImageView(this);
        brand.setImageResource(R.drawable.arena_wordmark);
        brand.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.setContentDescription("PowerArena");
        root.addView(brand,new LinearLayout.LayoutParams(dp(220),dp(55)));
        root.addView(label("Direct CS2 receiver",22));
        root.addView(label("No server required. Enter your SteamID64 values, save, then download each PC’s config from the address below. Keep this screen open during downloads.",15));
        EditText[] names=new EditText[2],ids=new EditText[2];
        for(int i=0;i<2;i++){
            root.addView(label(i==0?"Primary PC — drives the match display":"Secondary PC — optional completed-round card",17));
            LinearLayout row=new LinearLayout(this);
            names[i]=field(config==null?(i==0?"Player One":"Player Two"):config.names[i],"Display name",false);
            ids[i]=field(config==null?"":config.ids[i],"17-digit SteamID64",true);
            row.addView(names[i],new LinearLayout.LayoutParams(0,-2,1));
            row.addView(ids[i],new LinearLayout.LayoutParams(0,-2,2));root.addView(row);
        }
        CheckBox shared=new CheckBox(this);shared.setText("We play on the same team in the same match (enable secondary card)");shared.setChecked(config!=null&&config.shared);root.addView(shared);
        root.addView(label("Rendering profile",17));
        String[] profiles={"Auto","20","30","60"};
        Spinner fps=new Spinner(this);fps.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Auto (adaptive)","20 FPS (low power)","30 FPS","60 FPS"}));
        int selected=0;for(int i=0;i<profiles.length;i++)if(profiles[i].equals(fpsProfile))selected=i;
        fps.setSelection(selected);root.addView(fps);
        root.addView(label("Animation intensity",17));
        Spinner effects=new Spinner(this);effects.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Low","Balanced","High"}));
        effects.setSelection(Math.max(0,Math.min(2,intensity)));root.addView(effects);
        CheckBox diag=new CheckBox(this);diag.setText("Show FPS, render target and CPU draw diagnostics");diag.setChecked(diagnostics);root.addView(diag);
        CheckBox audio=new CheckBox(this);audio.setText("Enable local match audio (Sound Studio on PC)");
        audio.setChecked(prefs.getBoolean("sound_enabled",true));root.addView(audio);
        audio.setOnCheckedChangeListener((b,checked)->{
            prefs.edit().putBoolean("sound_enabled",checked).apply();
            if(soundPlayback!=null)soundPlayback.enabled(checked);
        });
        Runnable applyVisual=()->{
            fpsProfile=profiles[fps.getSelectedItemPosition()];intensity=effects.getSelectedItemPosition();diagnostics=diag.isChecked();
            lowPower=fpsProfile.equals("20");prefs.edit().putString("fps_profile",fpsProfile).putInt("intensity",intensity)
                .putBoolean("diagnostics",diagnostics).putBoolean("low_power",lowPower).apply();
        };
        TextView error=label("",15);error.setTextColor(0xffff8999);root.addView(error);
        info=label("",17);info.setTextColor(0xff83c7ff);root.addView(info);
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button save=button("Save / config links"),play=button("Start arena"),preview=button("Demo");
        buttons.addView(save,new LinearLayout.LayoutParams(0,-2,1));buttons.addView(play,new LinearLayout.LayoutParams(0,-2,1));buttons.addView(preview,new LinearLayout.LayoutParams(0,-2,1));root.addView(buttons);
        Button test=button("PC animation test (simulated only)");root.addView(test);
        Button reset=button("Reset pairing tokens");root.addView(reset);
        save.setOnClickListener(v->{
            try{
                String[] tokens=config==null?new String[]{DirectConfig.random(32),DirectConfig.random(32)}:config.tokens.clone();
                config=new DirectConfig(new String[]{names[0].getText().toString().trim(),names[1].getText().toString().trim()},
                    new String[]{ids[0].getText().toString().trim(),ids[1].getText().toString().trim()},tokens,shared.isChecked());
                applyVisual.run();demo=false;saveConfig(config);closeServer();refresh();error.setText("Saved. Download the config on each PC, then start arena.");
            }catch(IllegalArgumentException e){error.setText(e.getMessage());}
        });
        play.setOnClickListener(v->{
            if(config==null){error.setText("Save both player settings first.");return;}
            if(!names[0].getText().toString().trim().equals(config.names[0])||
               !names[1].getText().toString().trim().equals(config.names[1])||
               !ids[0].getText().toString().trim().equals(config.ids[0])||
               !ids[1].getText().toString().trim().equals(config.ids[1])||shared.isChecked()!=config.shared){
                error.setText("Save the changed player settings first.");return;}
            demo=false;applyVisual.run();saveConfig(config);display();
        });
        preview.setOnClickListener(v->{applyVisual.run();demo=true;sceneIndex=3;
            prefs.edit().putBoolean("low_power",lowPower).putBoolean("demo",true).apply();display();});
        test.setOnClickListener(v->{
            if(config==null){error.setText("Save player settings and download a config first.");return;}
            new AlertDialog.Builder(this).setTitle("Start PC animation test?")
                .setMessage("Real CS2 updates will be ignored until you exit test mode. Run PowerArena-Lab.bat or PowerArena-Test.bat on either configured PC. Press Select to exit test mode.")
                .setNegativeButton("Cancel",null).setPositiveButton("Start test",(d,w)->{
                    demo=false;testing=true;applyVisual.run();closeServer();display();
                }).show();
        });
        reset.setOnClickListener(v->{
            if(config==null)return;
            new AlertDialog.Builder(this).setTitle("Reset both pairing tokens?")
                .setMessage("Both previous PowerArena GSI files will stop working. Download new files and replace only the PowerArena file on each PC.")
                .setNegativeButton("Cancel",null).setPositiveButton("Reset",(d,w)->{
                    config=new DirectConfig(config.names,config.ids,new String[]{DirectConfig.random(32),DirectConfig.random(32)},config.shared);
                    saveConfig(config);closeServer();setupKey=DirectConfig.random(16);refresh();
                }).show();
        });
        setContentView(scroll);save.requestFocus();refresh();updateInfo();
    }
    private void updateInfo(){
        if(info==null)return;
        if(config==null){info.setText("Save player settings to enable config downloads.");return;}
        if(ip.isEmpty()){info.setText("No private IPv4 address. Connect Fire TV to your LAN.");return;}
        if(server==null||!"LISTENING".equals(server.status)){info.setText("Receiver: "+(server==null?"starting":server.status));return;}
        info.setText("On each PC open: http://"+ip+":"+DirectConfig.PORT+"/setup/"+setupKey+
            "\nPrimary: "+(server.engine.receiving(0)?"receiving":"waiting")+"   •   Secondary: "+(server.engine.receiving(1)?"receiving":"waiting")+
            "\nOpen the setup page for diagnostics and Sound Studio.\nPrivate LAN only. Links close when you leave settings.");
    }
    @Override protected void onResume(){super.onResume();resumed=true;immersive();refresh();}
    @Override protected void onPause(){resumed=false;testing=false;handler.removeCallbacks(liveTick);handler.removeCallbacks(demoTick);handler.removeCallbacks(delivery);deliveryPending.set(false);arena.running(false);closeServer();super.onPause();}
    @Override protected void onDestroy(){closeServer();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)immersive();}
    @Override public boolean onKeyDown(int code,KeyEvent event){
        if(!showingSettings&&event.getRepeatCount()==0){
            if(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_MENU){settings();return true;}
            if(demo&&(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT)){
                sceneIndex=(sceneIndex+(code==KeyEvent.KEYCODE_DPAD_RIGHT?1:ArenaState.DEMO_SCENES.length-1))%ArenaState.DEMO_SCENES.length;
                arena.update(ArenaState.demo(sceneIndex),"DEMO");handler.removeCallbacks(demoTick);handler.postDelayed(demoTick,6500);return true;
            }
        }
        return super.onKeyDown(code,event);
    }
    @Override public void onBackPressed(){
        if(showingSettings&&(config!=null||demo)){display();return;}
        super.onBackPressed();
    }
}

