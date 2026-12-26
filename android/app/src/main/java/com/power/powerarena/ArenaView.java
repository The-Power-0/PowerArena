package com.power.powerarena;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.Locale;

/** Hardware-accelerated, resolution-independent scene compositor; no video or per-frame bitmaps. */
final class ArenaView extends View {
    private static final int CT=0xff66b9ff,T=0xffffae55,INK=0xffeff5fc,MUTED=0xff97a9bc;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private static final String[] STAT_LABELS={"KILLS","DEATHS","ASSISTS","MVP"};
    private final RectF rect=new RectF();
    private final Typeface bold=Typeface.create("sans-serif-condensed",Typeface.BOLD);
    private final Typeface normal=Typeface.create("sans-serif",Typeface.NORMAL);
    private final Shader blue=new RadialGradient(160,260,650,new int[]{0x4a146eb8,0x00061018},null,Shader.TileMode.CLAMP);
    private final Shader orange=new RadialGradient(1120,260,650,new int[]{0x40b34c13,0x00061018},null,Shader.TileMode.CLAMP);
    private ArenaState state=ArenaState.idle();
    private final HypeTracker hype=new HypeTracker();
    private final MapAtmosphere mapAtmosphere=new MapAtmosphere();
    private final CinematicLighting lighting=new CinematicLighting();
    private final long motionStart=SystemClock.uptimeMillis();
    private float eventEnergy=.12f;
    private final Shader ctGlass=new LinearGradient(42,138,542,358,new int[]{0xe01b4168,0xf2091728},null,Shader.TileMode.CLAMP);
    private final Shader tGlass=new LinearGradient(1238,138,738,358,new int[]{0xe060361e,0xf21d1620},null,Shader.TileMode.CLAMP);
    private String hypeLabel="";
    private String status="CONNECTING";
    private long changed=SystemClock.uptimeMillis(),scoreChanged=changed;
    private boolean active,lowPower,demo,testing,diagnostics;
    private int intensity=1,frames;
    private long lastFrame,windowStart;
    private float measuredFps,drawAverage;
    private final RenderGovernor governor=new RenderGovernor();
    private int shade=0xff568de4,oldShade=shade,oldCt,oldT;
    private Shader glow=makeGlow(shade);
    ArenaView(Context c){super(c);setFocusable(true);setFocusableInTouchMode(true);
        setContentDescription("PowerArena match display. Press select for settings.");}
    void configure(String profile,int intensity,boolean diagnostics,boolean demo,boolean testing){
        governor.configure(profile);this.intensity=Math.max(0,Math.min(2,intensity));this.diagnostics=diagnostics;
        this.demo=demo;this.testing=testing;lastFrame=windowStart=0;frames=0;invalidate();
    }
    void running(boolean active){this.active=active;lastFrame=windowStart=0;frames=0;invalidate();}
    void update(ArenaState next,String message){
        if(message.equals(status)&&next.samePresentation(state))return;
        long now=SystemClock.uptimeMillis();
        boolean sourceChanged=!message.equals(status)||!next.map.equals(state.map)||(next.scene.equals("idle")!=state.scene.equals("idle"));
        boolean sceneChanged=next.id!=state.id||!next.scene.equals(state.scene)||!next.team.equals(state.team)||sourceChanged;
        if(sourceChanged){oldCt=next.ct;oldT=next.t;scoreChanged=now;}
        else if(next.ct!=state.ct||next.t!=state.t){oldCt=state.ct;oldT=state.t;scoreChanged=now;}
        String nextHype=hype.update(next,message);
        boolean spotlight=!next.mvp.isEmpty()&&!next.mvp.equals(state.mvp);
        if(sceneChanged||spotlight){
            oldShade=mix(oldShade,shade,ease((now-changed)/650f));shade=color(next);changed=now;glow=makeGlow(shade);
            eventEnergy=CinematicMotion.energy(next.scene,nextHype,!next.mvp.isEmpty());
        }else if(!nextHype.equals(hypeLabel)){
            // Late completed-round milestones enrich the current scene without replaying it.
            eventEnergy=Math.max(eventEnergy,CinematicMotion.energy(next.scene,nextHype,!next.mvp.isEmpty()));
        }
        if(!next.map.equals(state.map))mapAtmosphere.select(next.map);
        hypeLabel=nextHype;state=next;status=message;invalidate();
    }
    private static int color(ArenaState s){
        if(!s.mvp.isEmpty())return 0xffffcc72;
        switch(s.scene){
            case "bomb_planted":return 0xffff753d;
            case "bomb_defused":return 0xff5fd9ff;
            case "bomb_exploded":return 0xffff9850;
            case "round_win":return 0xff34e19a;
            case "round_loss":case "match_loss":return 0xffe45a72;
            case "match_win":return 0xffba91ff;
            case "match_draw":case "intermission":return 0xffc3b8ff;
            case "freeze":case "spectator":case "stale_score":return 0xffa5b5d9;
            case "idle":return 0xffde5274;
            default:return s.team.equals("T")?T:CT;
        }
    }
    private static Shader makeGlow(int color){
        return new RadialGradient(640,390,760,new int[]{(color&0xffffff)|0x44000000,0x00060b15},null,Shader.TileMode.CLAMP);
    }
    private int alpha(int color,int a){return (color&0xffffff)|(Math.max(0,Math.min(255,a))<<24);}
    private void solid(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void fill(Canvas c,int color,float l,float t,float r,float b){solid(color);c.drawRect(l,t,r,b,p);}
    private void stroke(int color,float width){p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setColor(color);}
    private void line(Canvas c,int color,float width,float x,float y,float x2,float y2){stroke(color,width);c.drawLine(x,y,x2,y2,p);}
    private void round(Canvas c,int color,float l,float t,float r,float b,float radius){solid(color);rect.set(l,t,r,b);c.drawRoundRect(rect,radius,radius,p);}
    private void text(Canvas c,String value,float x,float y,float size,int col,boolean heavy,Paint.Align align){
        solid(col);p.setTextSize(size);p.setTypeface(heavy?bold:normal);p.setTextAlign(align);c.drawText(value,x,y,p);
    }
    private String fit(String value,float size,float max){
        p.setTypeface(bold);p.setTextSize(size);
        if(p.measureText(value)<=max)return value;
        int n=value.length();while(n>0&&p.measureText(value,0,n)+p.measureText("…")>max)n--;
        return value.substring(0,n)+"…";
    }
    private static float clamp(float f){return Math.max(0f,Math.min(1f,f));}
    private static float ease(float f){f=clamp(f);return 1-(1-f)*(1-f)*(1-f);}
    private static int mix(int a,int b,float f){return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*f),
        (int)(Color.green(a)+(Color.green(b)-Color.green(a))*f),(int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f));}
    private boolean finished(){return state.scene.startsWith("round_")||state.scene.startsWith("match_")||state.scene.equals("intermission")||state.scene.equals("bomb_defused")||state.scene.equals("bomb_exploded");}
    private boolean celebration(){return state.scene.equals("round_win")||state.scene.equals("match_win")||!state.mvp.isEmpty();}
    private void shader(Canvas c,Shader shader){solid(Color.WHITE);p.setShader(shader);c.drawRect(0,0,1280,720,p);p.setShader(null);}
    private void atmosphere(Canvas c,float time,float age,int accent){
        mapAtmosphere.draw(c,time,lowPower);shader(c,blue);shader(c,orange);shader(c,glow);
        lighting.draw(c,time,accent,lowPower,intensity,eventEnergy,age);
        // Two depth planes, continuous sinusoidal movement (no periodic clock reset).
        int count=lowPower?8:intensity==2?36:20;
        for(int j=0;j<count;j++){
            float x=640+CinematicMotion.wave(time,35+j%7*4,j*.137f)*660;
            float y=360+CinematicMotion.wave(time,27+j%5*8,j*.193f)*365;
            float twinkle=.65f+.35f*CinematicMotion.wave(time,9+j%4,j*.17f);
            solid(alpha(j%3==0?T:accent,(int)((24+j%4*13)*twinkle)));
            c.drawCircle(x,y,1.1f+j%3*.7f,p);
        }
        // Distinct event choreography, bounded and time-based; no strobe or hidden timer.
        float progress=ease(age/2.4f);
        if(age<2.4f){
            int fade=(int)((35+95*eventEnergy)*CinematicMotion.pulse(age,2.4f));
            switch(state.scene){
                case "warmup":case "freeze":case "live":
                    for(int i=0;i<4;i++){float reach=640*progress+i*18;line(c,alpha(accent,fade),3,640-reach,95+i*14,640+reach,95+i*14);}
                    break;
                case "bomb_planted":case "bomb_defused":case "bomb_exploded":
                    for(int i=0;i<3;i++){float r=55+700*progress+i*36;stroke(alpha(accent,fade/(i+1)),4-i);c.drawCircle(640,380,r,p);}
                    break;
                case "intermission":
                    for(int i=0;i<5;i++){float x=progress*1340-30+i*45;line(c,alpha(CT,fade),9,x,90,x-220,670);
                        line(c,alpha(T,fade),9,1280-x,90,1500-x,670);}
                    break;
                case "round_loss":case "match_loss":
                    for(int i=0;i<5;i++){float y=150+i*100+progress*80;line(c,alpha(accent,fade/2),2,40,y,1240,y);}
                    break;
                case "round_win":case "match_win":case "match_draw":case "round_over":
                    float r=80+790*progress;stroke(alpha(accent,fade),5);c.drawCircle(640,380,r,p);
                    stroke(alpha(accent,fade/2),2);c.drawCircle(640,380,r*.75f,p);break;
                default:break;
            }
        }
        if(celebration()&&age<5f){
            int n=CinematicMotion.particles(intensity,lowPower,eventEnergy);
            for(int i=0;i<n;i++){
                float theta=(float)(i*2.39996),velocity=(55+(i%9)*17)*(.6f+eventEnergy*.5f);
                float x=640+(float)Math.cos(theta)*velocity*age,y=380+(float)Math.sin(theta)*velocity*age+24*age*age;
                int color=i%3==0?0xffffcf74:i%3==1?accent:0xffeef7ff;
                c.save();c.translate(x,y);c.rotate(i*37+age*60);fill(c,alpha(color,(int)(145*CinematicMotion.pulse(age,5f))),-3,-7,3,7);c.restore();
            }
        }
    }
    private void scorePanel(Canvas c,float x,int value,int old,int color,String name,boolean own,float scoreAge){
        float w=500,y=138,h=220;
        // Keep score geometry anchored; only actual score changes animate the digits.
        path.reset();path.moveTo(x+20,y);path.lineTo(x+w-18,y);path.lineTo(x+w,y+18);
        path.lineTo(x+w,y+h-18);path.lineTo(x+w-18,y+h);path.lineTo(x,y+h);
        path.lineTo(x,y+20);path.close();
        solid(Color.WHITE);p.setShader(x<640?ctGlass:tGlass);c.drawPath(path,p);p.setShader(null);
        stroke(alpha(color,own?155:75),1.7f);c.drawPath(path,p);
        float pulse=CinematicMotion.pulse(scoreAge,1.5f);
        fill(c,alpha(color,own?225:95),x+28,y+1,x+w-28,y+4);
        if(own)fill(c,alpha(color,50+(int)(pulse*105)),x+28,y+h-4,x+w-28,y+h-1);
        text(c,name,x+30,y+43,23,color,true,Paint.Align.LEFT);
        if(own)text(c,"YOUR SIDE",x+w-28,y+43,15,color,true,Paint.Align.RIGHT);
        float f=CinematicMotion.enter(scoreAge,.58f);
        c.save();c.clipRect(x+22,y+54,x+w-22,y+h-10);
        if(old!=value&&f<1)text(c,Integer.toString(old),x+w/2,y+177-46*f,134,alpha(INK,(int)(255*(1-f))),true,Paint.Align.CENTER);
        text(c,Integer.toString(value),x+w/2,y+177+(old==value?0:46*(1-f)),134,alpha(INK,old==value?255:(int)(255*f)),true,Paint.Align.CENTER);
        c.restore();
        // Accent corners rather than a regulation-only progress meter.
        line(c,alpha(color,145),2,x+19,y+h-16,x+55,y+h-16);
        line(c,alpha(color,145),2,x+w-55,y+h-16,x+w-19,y+h-16);
    }
    private void event(Canvas c,float age,int accent){
        float f=CinematicMotion.enter(age,.72f);float y=397+10*(1-f);
        // Central event lockup with distinct glyphs, unobstructed score.
        round(c,0xf00b1422,291,y,989,y+105,11);
        line(c,alpha(accent,140),2,309,y+4,971,y+4);
        String title=headline(state.scene),sub=subtitle(state.scene);
        if(!state.mvp.isEmpty()){sub=title+"  •  ROUND MVP";title=state.mvp.toUpperCase(Locale.ROOT);}
        float titleSize=48+4*f;
        text(c,fit(title,titleSize,648),640,y+59,titleSize,accent,true,Paint.Align.CENTER);
        text(c,sub,640,y+87,16,MUTED,true,Paint.Align.CENTER);
        if(!hypeLabel.isEmpty()){round(c,0xea182233,437,365,843,390,8);text(c,fit(hypeLabel.toUpperCase(Locale.ROOT),16,380),640,383,16,0xffffcc72,true,Paint.Align.CENTER);}
        // Geometric wings animate outwards behind the lockup.
        float wing=245*CinematicMotion.enter(age,.95f);
        line(c,alpha(accent,130),3,275,y+52,275-wing,y+52);
        line(c,alpha(accent,130),3,1005,y+52,1005+wing,y+52);
        for(int i=0;i<4;i++){
            float d=12+i*15;
            line(c,alpha(accent,70-i*12),2,280-d,y+43,270-d,y+61);
            line(c,alpha(accent,70-i*12),2,1000+d,y+43,1010+d,y+61);
        }
    }
    private void card(Canvas c,ArenaState.Card card,int i,int accent,float age){
        float x=42+i*602,y=530+14*(1-ease(Math.max(0,age-.12f*i)/.55f));
        round(c,0xe10c1927,x,y,x+594,y+124,12);
        line(c,alpha(accent,150),2,x+14,y+2,x+580,y+2);
        text(c,fit(card.name.toUpperCase(Locale.ROOT),24,340),x+20,y+30,24,INK,true,Paint.Align.LEFT);
        text(c,card.stats==null?"WAITING FOR VERIFIED STATS":"LAST COMPLETED ROUND",x+574,y+28,12,MUTED,true,Paint.Align.RIGHT);
        for(int j=0;j<4;j++){
            float px=x+75+j*148;
            text(c,STAT_LABELS[j],px,y+49,12,MUTED,true,Paint.Align.CENTER);
            text(c,card.stats==null||card.stats[j]<0?"—":Integer.toString(card.stats[j]),px,y+77,27,INK,true,Paint.Align.CENTER);
            if(j<3)line(c,0x225b7490,1,x+148*(j+1),y+40,x+148*(j+1),y+80);
        }
        line(c,0x335b7490,1,x+16,y+84,x+578,y+84);
        if(card.loadout!=null){
            text(c,"BUY PHASE",x+20,y+100,11,MUTED,true,Paint.Align.LEFT);
            text(c,fit(card.loadout.primary.isEmpty()?"—":card.loadout.primary,19,245),x+112,y+110,19,accent,true,Paint.Align.LEFT);
            text(c,fit(card.loadout.secondary.isEmpty()?"—":card.loadout.secondary,19,200),x+375,y+110,19,INK,true,Paint.Align.LEFT);
            // Original abstract slot glyphs, not copied game models or artwork.
            fill(c,alpha(accent,150),x+90,y+96,x+104,y+100);fill(c,alpha(accent,150),x+90,y+96,x+94,y+108);
            fill(c,0x90eff5fc,x+353,y+96,x+365,y+100);fill(c,0x90eff5fc,x+353,y+96,x+357,y+108);
        }else text(c,"LOADOUT — BUY PHASE SNAPSHOT UNAVAILABLE",x+20,y+108,12,MUTED,true,Paint.Align.LEFT);
    }
    private void drawTimeline(Canvas c){
        String history=state.timeline;if(history.isEmpty())return;
        int n=history.length();float start=166,end=1133,step=(end-start)/n,bar=Math.min(22,step*.83f);
        text(c,"ROUND HISTORY",42,525,13,MUTED,true,Paint.Align.LEFT);
        for(int i=0;i<n;i++){
            char ch=history.charAt(i);int color=ch=='C'?CT:ch=='T'?T:0xff526071;
            float x=start+i*step;round(c,alpha(color,ch=='?'?120:230),x,515,x+bar,526,Math.min(3,bar*.3f));
        }
        text(c,"GRAY: UNKNOWN",1238,525,12,MUTED,true,Paint.Align.RIGHT);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(0xff060b15);
        float scale=Math.min(getWidth()/1280f,getHeight()/720f);if(scale<=0)return;
        c.save();c.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);c.scale(scale,scale);
        long drawStart=System.nanoTime();long now=SystemClock.uptimeMillis();
        lowPower=governor.target()==20||intensity==0;
        float time=(now-motionStart)/1000f,age=(now-changed)/1000f;
        int accent=mix(oldShade,shade,ease(age/.65f));atmosphere(c,time,age,accent);
        text(c,"POWER",43,62,30,INK,true,Paint.Align.LEFT);text(c,"ARENA",139,62,30,accent,true,Paint.Align.LEFT);
        text(c,status,1234,58,18,testing?0xffffc066:status.equals("CONNECTED")?0xff77dba8:MUTED,true,Paint.Align.RIGHT);
        line(c,0x335b7490,1,42,78,1238,78);
        if(state.scene.equals("idle")){
            float breath=(float)Math.sin(time*.8f);
            stroke(alpha(accent,43),2);c.drawCircle(640,347,164+breath*6,p);c.drawCircle(640,347,204+breath*6,p);
            text(c,"POWERARENA",640,346,104,INK,true,Paint.Align.CENTER);
            text(c,testing?"AWAITING PC TEST COMMAND":demo?"DEMO MODE":"AWAITING MATCH",640,400,28,accent,true,Paint.Align.CENTER);
            text(c,testing?"Run PowerArena-Lab.bat on a configured PC":"Select to open settings",640,447,20,MUTED,false,Paint.Align.CENTER);
        }else{
            String map=state.map.replace("de_","").replace('_',' ').toUpperCase(Locale.ROOT);
            text(c,fit(map+"  /  "+state.game.toUpperCase(Locale.ROOT),20,700),640,111,20,MUTED,true,Paint.Align.CENTER);
            float scoreAge=(now-scoreChanged)/1000f;
            scorePanel(c,42,state.ct,oldCt,CT,"COUNTER-TERRORISTS",state.team.equals("CT"),scoreAge);
            scorePanel(c,738,state.t,oldT,T,"TERRORISTS",state.team.equals("T"),scoreAge);
            round(c,0xdd101b2a,560,185,720,310,16);stroke(alpha(accent,112),2);rect.set(560,185,720,310);c.drawRoundRect(rect,16,16,p);
            boolean scoreOnly=ArenaState.scoreOnly(state.scene);
            text(c,scoreOnly?"PLAYED":state.scene.startsWith("match_")?"FINAL":"ROUND",640,217,17,MUTED,true,Paint.Align.CENTER);
            int round=scoreOnly?state.ct+state.t:testing?Math.max(1,state.round):Math.max(1,state.ct+state.t+(finished()?0:1));
            text(c,Integer.toString(round),640,276,51,INK,true,Paint.Align.CENTER);
            event(c,age,accent);drawTimeline(c);
            for(int i=0;i<state.cards.length;i++)card(c,state.cards[i],i,accent,age);
        }
        text(c,testing?"SIMULATED TEST  •  REAL GSI DISABLED":demo?"SIMULATED DEMO  •  LEFT / RIGHT: SCENE":"LOCAL  •  MATCH ATMOSPHERE",43,686,15,MUTED,true,Paint.Align.LEFT);
        if(diagnostics){
            round(c,0xe3101828,858,14,1112,41,6);
            text(c,String.format(Locale.ROOT,"%.0f FPS / %d TARGET  %.1f ms CPU",measuredFps,governor.target(),drawAverage),
                1099,32,13,INK,true,Paint.Align.RIGHT);
        }
        text(c,"SELECT: SETTINGS    v0.11.0",1236,686,15,MUTED,true,Paint.Align.RIGHT);
        c.restore();
        float drawMs=(System.nanoTime()-drawStart)/1000000f;
        float interval=lastFrame==0?0:now-lastFrame;lastFrame=now;
        drawAverage=drawAverage==0?drawMs:drawAverage*.9f+drawMs*.1f;
        if(windowStart==0)windowStart=now;frames++;
        if(now-windowStart>=1000){measuredFps=frames*1000f/(now-windowStart);windowStart=now;frames=0;}
        governor.sample(drawMs,interval);
        if(active&&isShown()){
            if(governor.target()==60)postInvalidateOnAnimation();
            else postInvalidateDelayed(Math.max(1,Math.round(1000f/governor.target()-drawMs)));
        }
    }
    static String headline(String s){
        switch(s){
            case "warmup":return "WARMUP";
            case "freeze":return "GET READY";
            case "live":return "ROUND LIVE";
            case "spectator":return "MATCH SCORE";
            case "stale_score":return "LAST KNOWN SCORE";
            case "bomb_planted":return "BOMB PLANTED";
            case "bomb_defused":return "BOMB DEFUSED";
            case "bomb_exploded":return "BOMB EXPLODED";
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
    private static String subtitle(String s){
        switch(s){
            case "warmup":return "PREPARING THE ARENA";
            case "freeze":return "BUY PHASE";
            case "live":return "MAKE EVERY ROUND COUNT";
            case "spectator":return "SCORE ONLY  •  PLAYER VIEW UNAVAILABLE";
            case "stale_score":return "SCORE MAY BE OUT OF DATE  •  WAITING FOR GSI";
            case "bomb_planted":return "OBJECTIVE ACTIVE";
            case "bomb_defused":return "ROUND OBJECTIVE SECURED";
            case "bomb_exploded":return "ROUND OBJECTIVE COMPLETE";
            case "round_win":return "ROUND SECURED";
            case "round_loss":return "RESET FOR THE NEXT ROUND";
            case "intermission":return "SIDE SWITCH";
            case "match_win":return "MATCH WON";
            case "match_loss":return "MATCH LOST";
            case "match_draw":return "MATCH TIED";
            default:return "ROUND RESULT";
        }
    }
}
