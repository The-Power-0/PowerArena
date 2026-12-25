package com.power.powerarena;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.Locale;

final class ArenaView extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave=new Path();
    private final Typeface bold=Typeface.create("sans-serif-condensed",Typeface.BOLD);
    private final Typeface normal=Typeface.create("sans-serif",Typeface.NORMAL);
    private final RectF rect=new RectF();
    private ArenaState state=ArenaState.idle();
    private String status="CONNECTING";
    private long changed=SystemClock.uptimeMillis();
    private boolean active, lowPower, demo;
    private int shade=0xff568de4, oldShade=shade;
    private Shader glow;
    private static final int CT=0xff74b5fe,T=0xffffb56c,INK=0xffe9f3ff,MUTED=0xff92a8c4;
    ArenaView(Context c){super(c);setFocusable(true);setFocusableInTouchMode(true);
        glow=makeGlow(shade);setContentDescription("PowerArena match display. Press select for settings.");}
    void configure(boolean lowPower,boolean demo){this.lowPower=lowPower;this.demo=demo;invalidate();}
    void running(boolean active){this.active=active;invalidate();}
    void update(ArenaState next,String message){
        if(next.id!=state.id||!next.scene.equals(state.scene)||!next.team.equals(state.team)||!message.equals(status)){
            changed=SystemClock.uptimeMillis();oldShade=shade;shade=color(next);glow=makeGlow(shade);
        }
        state=next;status=message;invalidate();
    }
    private static int color(ArenaState s){
        if(!s.mvp.isEmpty())return 0xffe9ac40;
        switch(s.scene){
            case "round_win":return 0xff30cf86;
            case "round_loss":case "match_loss":return 0xffee5065;
            case "match_win":return 0xffb489fc;
            case "freeze":return 0xff92addb;
            case "idle":return 0xff456a9f;
            default:return s.team.equals("T")?0xffff9c38:0xff429bff;
        }
    }
    private Shader makeGlow(int color){
        return new RadialGradient(640,340,720,new int[]{(color&0xffffff)|0x49000000,0x00060b15},null,Shader.TileMode.CLAMP);
    }
    private void fill(Canvas c,int color,float a,float b,float x,float y){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRect(a,b,x,y,p);
    }
    private void text(Canvas c,String value,float x,float y,float size,int col,boolean heavy,Paint.Align align){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(col);p.setTextSize(size);
        p.setTypeface(heavy?bold:normal);p.setTextAlign(align);c.drawText(value,x,y,p);
    }
    private String fit(String text,float size,float max){
        p.setTypeface(bold);p.setTextSize(size);
        if(p.measureText(text)<=max)return text;
        int len=text.length();while(len>0&&p.measureText(text,0,len)+p.measureText("…")>max)len--;
        return text.substring(0,len)+"…";
    }
    private static int mix(int a,int b,float f){
        return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*f),
                (int)(Color.green(a)+(Color.green(b)-Color.green(a))*f),
                (int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        c.drawColor(0xff060b15);
        float scale=Math.min(getWidth()/1280f,getHeight()/720f);
        if(scale<=0)return;
        c.save();c.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);c.scale(scale,scale);
        long now=SystemClock.uptimeMillis();float time=(now%120000L)/1000f;
        float fade=Math.min(1f,(now-changed)/900f);int accent=mix(oldShade,shade,fade);
        // One cached radial shader + a handful of animated paths. No per-frame bitmaps.
        p.setStyle(Paint.Style.FILL);p.setShader(glow);p.setColor(Color.WHITE);c.drawRect(0,0,1280,720,p);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);
        int lines=lowPower?3:6;
        for(int j=0;j<lines;j++){
            wave.reset();
            for(int x=0;x<=1280;x+=40){
                float y=542+j*18+(float)Math.sin(x*.008+time*.7+j*.6)*29+
                        (float)Math.sin(x*.003-time*.5)*18;
                if(x==0)wave.moveTo(x,y);else wave.lineTo(x,y);
            }
            p.setColor((accent&0xffffff)|((18+j*5)<<24));c.drawPath(wave,p);
        }
        p.setStyle(Paint.Style.FILL);
        if(!lowPower){
            for(int i=0;i<30;i++){
                float x=(i*139.7f+time*(4+i%3)*2)%1280;
                float y=(i*73.3f-time*(5+i%4)+4000)%720;
                p.setColor((accent&0xffffff)|0x57000000);c.drawCircle(x,y,1.3f+(i%3)*.35f,p);
            }
        }
        fill(c,accent,0,0,1280,3);fill(c,0x22ffffff,48,91,1232,92);
        text(c,"POWER",48,62,32,INK,true,Paint.Align.LEFT);
        text(c,"ARENA",148,62,32,accent,true,Paint.Align.LEFT);
        text(c,status,1230,56,17,status.equals("CONNECTED")?0xff77dba8:MUTED,true,Paint.Align.RIGHT);
        boolean idle=state.scene.equals("idle");
        if(idle){
            text(c,"POWERARENA",640,335,96,INK,true,Paint.Align.CENTER);
            text(c,demo?"DEMO MODE":"WAITING FOR MATCH",640,394,27,accent,true,Paint.Align.CENTER);
            text(c,"Select to open settings",640,445,21,MUTED,false,Paint.Align.CENTER);
        }else{
            String map=state.map.replace("de_","").replace('_',' ').toUpperCase(Locale.ROOT);
            text(c,fit(map+"   /   "+state.game.toUpperCase(Locale.ROOT),20,690),640,129,20,MUTED,true,Paint.Align.CENTER);
            float top=151,bottom=349;
            panel(c,48,top,530,bottom,CT);panel(c,750,top,1232,bottom,T);
            text(c,"COUNTER-TERRORISTS",289,186,20,CT,true,Paint.Align.CENTER);
            text(c,"TERRORISTS",991,186,20,T,true,Paint.Align.CENTER);
            text(c,Integer.toString(state.ct),289,315,126,INK,true,Paint.Align.CENTER);
            text(c,Integer.toString(state.t),991,315,126,INK,true,Paint.Align.CENTER);
            boolean completed=state.scene.startsWith("round_")||state.scene.startsWith("match_")||state.scene.equals("intermission");
            text(c,state.scene.startsWith("match_")?"FINAL":"ROUND",640,214,16,MUTED,true,Paint.Align.CENTER);
            text(c,Integer.toString(Math.max(1,state.ct+state.t+(completed?0:1))),640,269,46,INK,true,Paint.Align.CENTER);
            String headline=state.mvp.isEmpty()?headline(state.scene):"MVP  /  "+state.mvp.toUpperCase(Locale.ROOT);
            text(c,fit(headline,54,1170),640,426,54,accent,true,Paint.Align.CENTER);
            if(!state.mvp.isEmpty())text(c,headline(state.scene),640,462,20,INK,true,Paint.Align.CENTER);
            for(int i=0;i<state.cards.length;i++){
                ArenaState.Card card=state.cards[i];if(card.stats==null)continue;
                float x=48+i*602;
                panel(c,x,492,x+582,649,accent);
                text(c,fit(card.name.toUpperCase(Locale.ROOT),25,540),x+20,526,25,INK,true,Paint.Align.LEFT);
                String[] names={"K","D","A","MVP"};
                for(int j=0;j<4;j++){
                    float px=x+72+j*145;
                    text(c,names[j],px,564,14,MUTED,true,Paint.Align.CENTER);
                    text(c,Integer.toString(card.stats[j]),px,610,35,INK,true,Paint.Align.CENTER);
                }
                text(c,"COMPLETED ROUND TOTALS",x+20,639,12,MUTED,true,Paint.Align.LEFT);
            }
        }
        text(c,demo?"SIMULATED DEMO  •  LEFT / RIGHT: SCENE":"LOCAL  •  COMPETITIVE-CONSERVATIVE",48,693,15,MUTED,true,Paint.Align.LEFT);
        text(c,"SELECT: SETTINGS    v0.3.0",1232,693,15,MUTED,true,Paint.Align.RIGHT);
        c.restore();
        if(active&&isShown())postInvalidateDelayed(lowPower?50:33);
    }
    private void panel(Canvas c,float x,float y,float right,float bottom,int color){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(0xc0101c2d);
        rect.set(x,y,right,bottom);c.drawRoundRect(rect,12,12,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor((color&0xffffff)|0x65000000);
        c.drawRoundRect(rect,12,12,p);p.setStyle(Paint.Style.FILL);
        fill(c,color,x+12,y,right-12,y+3);
    }
    static String headline(String s){
        switch(s){
            case "warmup":return "WARMUP";
            case "freeze":return "GET READY";
            case "live":return "IN THE ARENA";
            case "round_win":return "ROUND WON";
            case "round_loss":return "ROUND LOST";
            case "round_over":return "ROUND COMPLETE";
            case "intermission":return "HALFTIME";
            case "match_win":return "VICTORY";
            case "match_loss":return "MATCH COMPLETE";
            case "match_draw":return "DRAW";
            default:return "POWERARENA";
        }
    }
}
