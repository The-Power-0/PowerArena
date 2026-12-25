package com.power.powerarena;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ArenaView arena;
    private ArenaClient client;
    private SharedPreferences prefs;
    private String endpoint="";
    private boolean demo, lowPower, showingSettings, resumed;
    private int sceneIndex=3;
    private final Runnable demoTick=new Runnable(){
        public void run(){
            if(resumed && demo && !showingSettings){
                sceneIndex=(sceneIndex+1)%9;arena.update(ArenaState.demo(sceneIndex),"DEMO");
                handler.postDelayed(this,6500);
            }
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs=getSharedPreferences("arena",MODE_PRIVATE);
        endpoint=prefs.getString("endpoint","");
        lowPower=prefs.getBoolean("low_power",false);
        demo=prefs.getBoolean("demo",false);
        arena=new ArenaView(this);
        client=new ArenaClient((state,status)->{if(resumed&&!showingSettings&&!demo)arena.update(state,status);});
        if(endpoint.isEmpty()&&!demo)settings();else display();
    }
    private void immersive(){
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    private void stop(){
        client.stop();handler.removeCallbacks(demoTick);arena.running(false);
    }
    private void start(){
        if(!resumed||showingSettings)return;
        stop();arena.configure(lowPower,demo);arena.running(true);
        if(demo){
            arena.update(ArenaState.demo(sceneIndex),"DEMO");
            handler.postDelayed(demoTick,6500);
        }else if(!endpoint.isEmpty()){client.start(endpoint);}
    }
    private void display(){
        showingSettings=false;
        if(arena.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)arena.getParent()).removeView(arena);
        setContentView(arena);arena.requestFocus();immersive();start();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int sp){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(0xffe7effb);return t;
    }
    private Button button(String title){Button b=new Button(this);b.setText(title);b.setAllCaps(false);return b;}
    private void settings(){
        stop();showingSettings=true;immersive();
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(40),dp(24),dp(40),dp(24));root.setBackgroundColor(0xff0b1424);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root);
        TextView title=label("PowerArena  /  Connection",28);root.addView(title);
        TextView help=label("Enter the PowerArena server's private LAN IP and port. No Home Assistant credentials are needed.",16);
        root.addView(help);
        EditText address=new EditText(this);address.setSingleLine(true);address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        address.setText(endpoint);address.setHint("192.168.1.10:8787");address.setSelectAllOnFocus(true);
        root.addView(address,new LinearLayout.LayoutParams(-1,-2));
        CheckBox power=new CheckBox(this);power.setText("Low power mode (20 FPS, fewer effects)");power.setChecked(lowPower);root.addView(power);
        TextView error=label("",15);error.setTextColor(0xffff8999);root.addView(error);
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button connect=button("Connect / save"), preview=button("Demo mode"), cancel=button("Back");
        buttons.addView(connect,new LinearLayout.LayoutParams(0,-2,1));buttons.addView(preview,new LinearLayout.LayoutParams(0,-2,1));buttons.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(buttons);
        connect.setOnClickListener(v->{
            try{endpoint=Endpoint.normalize(address.getText().toString());lowPower=power.isChecked();demo=false;save();display();}
            catch(IllegalArgumentException e){error.setText(e.getMessage());address.requestFocus();}
        });
        preview.setOnClickListener(v->{lowPower=power.isChecked();demo=true;sceneIndex=3;save();display();});
        cancel.setOnClickListener(v->{if(endpoint.isEmpty()&&!demo)finish();else display();});
        setContentView(scroll);connect.requestFocus();
    }
    private void save(){prefs.edit().putString("endpoint",endpoint).putBoolean("low_power",lowPower).putBoolean("demo",demo).apply();}
    @Override protected void onResume(){super.onResume();resumed=true;immersive();start();}
    @Override protected void onPause(){resumed=false;stop();super.onPause();}
    @Override protected void onDestroy(){stop();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)immersive();}
    @Override public boolean onKeyDown(int code, KeyEvent event){
        if(!showingSettings && event.getRepeatCount()==0){
            if(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_MENU){settings();return true;}
            if(demo&&(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT)){
                sceneIndex=(sceneIndex+(code==KeyEvent.KEYCODE_DPAD_RIGHT?1:8))%9;
                arena.update(ArenaState.demo(sceneIndex),"DEMO");handler.removeCallbacks(demoTick);handler.postDelayed(demoTick,6500);return true;
            }
        }
        return super.onKeyDown(code,event);
    }
    @Override public void onBackPressed(){
        if(showingSettings && (!endpoint.isEmpty()||demo)){display();return;}
        super.onBackPressed();
    }
}
