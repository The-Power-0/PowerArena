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
    private final RectF rect=new RectF();
    private final Typeface bold=Typeface.create("sans-serif-condensed",Typeface.BOLD);
    private final Typeface normal=Typeface.create("sans-serif",Typeface.NORMAL);
    private final Shader blue=new RadialGradient(160,260,650,new int[]{0x4a146eb8,0x00061018},null,Shader.TileMode.CLAMP);
    private final Shader orange=new RadialGradient(1120,260,650,new int[]{0x40b34c13,0x00061018},null,Shader.TileMode.CLAMP);
    private ArenaState state=ArenaState.idle();
    private final HypeTracker hype=new HypeTracker();
    private final MapAtmosphere mapAtmosphere=new MapAtmosphere();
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
        long now=SystemClock.uptimeMillis();
        if(next.ct!=state.ct||next.t!=state.t){oldCt=state.ct;oldT=state.t;scoreChanged=now;}
        if(next.id!=state.id||!next.scene.equals(state.scene)||!next.team.equals(state.team)||!message.equals(status)){
            changed=now;oldShade=shade;shade=color(next);glow=makeGlow(shade);
        }
        if(!next.map.equals(state.map))mapAtmosphere.select(next.map);
        hypeLabel=hype.update(next,message);state=next;status=message;invalidate();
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
            case "freeze":return 0xffa5b5d9;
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
        // Perspective floor and slow, non-tactical arena light ribbons.
        for(int i=0;i<9;i++)line(c,0x122c516b,1,640+(i-4)*48,372,640+(i-4)*330,720);
        for(int i=0;i<5;i++){float y=400+i*i*18;line(c,0x112c516b,1,0,y,1280,y);}
        int ribbons=lowPower?2:intensity==2?8:5;
        for(int j=0;j<ribbons;j++){
            path.reset();float y=150+j*79;
            path.moveTo(-140,y+85);path.cubicTo(325,y-90+(float)Math.sin(time*.32+j)*33,920,y+105,1420,y-60);
            stroke(alpha(j%2==0?accent:CT,12+j*3),2.5f+j*.3f);c.drawPath(path,p);
        }
        int count=lowPower?10:intensity==2?48:28;
        for(int j=0;j<count;j++){
            float x=(j*197.1f+time*(2+j%5)*7)%1280f,y=(j*97.3f-time*(3+j%4)*5+20000)%720f;
            solid(alpha(j%3==0?T:accent,18+j%4*12));c.drawCircle(x,y,1.2f+j%3*.55f,p);
        }
        // Distinct event choreography, bounded and time-based; no strobe or hidden timer.
        float progress=ease(age/2.4f);
        if(age<2.4f){
            int fade=(int)(105*(1-progress));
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
            int n=lowPower?15:intensity==2?100:50;
            for(int i=0;i<n;i++){
                float theta=(float)(i*2.39996),velocity=60+(i%9)*19;
                float x=640+(float)Math.cos(theta)*velocity*age,y=380+(float)Math.sin(theta)*velocity*age+24*age*age;
                int color=i%3==0?0xffffcf74:i%3==1?accent:0xffeef7ff;
                c.save();c.translate(x,y);c.rotate(i*37+age*60);fill(c,alpha(color,(int)(160*(1-age/5))),-3,-7,3,7);c.restore();
            }
        }
        // Slowly pulsing border (not a countdown or a signal tied to hidden timing).
        int border=state.scene.equals("bomb_planted")?(int)(100+40*Math.sin(time*1.7)):100;
        stroke(alpha(accent,border),3);rect.set(18,18,1262,702);c.drawRoundRect(rect,22,22,p);
    }
    private void scorePanel(Canvas c,float x,int value,int old,int color,String name,boolean own,float scoreAge,float sceneAge){
        float w=500,y=138,h=220;
        float reveal=ease(sceneAge/.65f);c.save();c.translate((x<640?-1:1)*(1-reveal)*24,0);
        round(c,0xe00a1523,x,y,x+w,y+h,16);
        round(c,alpha(color,own?35:15),x+2,y+2,x+w-2,y+h-2,15);
        stroke(alpha(color,own?160:65),own?2.5f:1.2f);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,16,16,p);
        fill(c,color,x+16,y+18,x+22,y+h-18);
        text(c,name,x+34,y+43,24,color,true,Paint.Align.LEFT);
        if(own)text(c,"YOUR SIDE",x+w-26,y+43,16,color,true,Paint.Align.RIGHT);
        float f=ease(scoreAge/.50f);
        // Adjacent score transition uses positional motion, never synthetic intermediate scores.
        c.save();c.clipRect(x+28,y+53,x+w-28,y+h-35);
        if(old!=value&&f<1){text(c,Integer.toString(old),x+w/2,y+171-42*f,120,alpha(INK,(int)(255*(1-f))),true,Paint.Align.CENTER);}
        text(c,Integer.toString(value),x+w/2,y+171+42*(1-f),120,alpha(INK,old==value?255:(int)(255*f)),true,Paint.Align.CENTER);c.restore();
        int limit=Math.max(13,Math.min(25,value+1));
        float bw=(w-56f)/limit;
        for(int i=0;i<limit;i++)round(c,alpha(color,i<value?215:35),x+28+i*bw,y+h-27,x+28+(i+1)*bw-3,y+h-18,3);
        c.restore();
    }
    private void event(Canvas c,float age,int accent){
        float f=ease(age/.55f);float y=397+22*(1-f);
        // Central event lockup with distinct glyphs, unobstructed score.
        round(c,0xdd0b1422,291,y,989,y+105,15);
        line(c,alpha(accent,140),2,309,y+4,971,y+4);
        String title=headline(state.scene),sub=subtitle(state.scene);
        if(!state.mvp.isEmpty()){sub=title+"  •  ROUND MVP";title=state.mvp.toUpperCase(Locale.ROOT);}
        text(c,fit(title,49,648),640,y+59,49,accent,true,Paint.Align.CENTER);
        text(c,sub,640,y+87,16,MUTED,true,Paint.Align.CENTER);
        if(!hypeLabel.isEmpty()){round(c,0xea182233,437,365,843,390,8);text(c,fit(hypeLabel.toUpperCase(Locale.ROOT),16,380),640,383,16,0xffffcc72,true,Paint.Align.CENTER);}
        // Geometric wings animate outwards behind the lockup.
        float wing=245*ease(age/.7f);
        line(c,alpha(accent,130),3,275,y+52,275-wing,y+52);
        line(c,alpha(accent,130),3,1005,y+52,1005+wing,y+52);
        for(int i=0;i<4;i++){
            float d=12+i*15;
            line(c,alpha(accent,70-i*12),2,280-d,y+43,270-d,y+61);
            line(c,alpha(accent,70-i*12),2,1000+d,y+43,1010+d,y+61);
        }
    }
    private void card(Canvas c,ArenaState.Card card,int i,int accent,float age){
        if(card.stats==null)return;
        float x=42+i*602,y=530+14*(1-ease(Math.max(0,age-.12f*i)/.55f));
        round(c,0xe10c1927,x,y,x+594,y+124,12);
        line(c,alpha(accent,150),2,x+14,y+2,x+580,y+2);
        text(c,fit(card.name.toUpperCase(Locale.ROOT),24,340),x+20,y+30,24,INK,true,Paint.Align.LEFT);
        text(c,"LAST COMPLETED ROUND",x+574,y+28,12,MUTED,true,Paint.Align.RIGHT);
        String[] names={"KILLS","DEATHS","ASSISTS","MVP"};
        for(int j=0;j<4;j++){
            float px=x+75+j*148;
            text(c,names[j],px,y+56,12,MUTED,true,Paint.Align.CENTER);
            text(c,Integer.toString(card.stats[j]),px,y+98,34,INK,true,Paint.Align.CENTER);
            if(j<3)line(c,0x225b7490,1,x+148*(j+1),y+48,x+148*(j+1),y+108);
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(0xff060b15);
        float scale=Math.min(getWidth()/1280f,getHeight()/720f);if(scale<=0)return;
        c.save();c.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);c.scale(scale,scale);
        long drawStart=System.nanoTime();long now=SystemClock.uptimeMillis();
        lowPower=governor.target()==20||intensity==0;
        float time=(now%120000L)/1000f,age=(now-changed)/1000f;
        int accent=mix(oldShade,shade,ease(age/.65f));atmosphere(c,time,age,accent);
        text(c,"POWER",43,62,30,INK,true,Paint.Align.LEFT);text(c,"ARENA",139,62,30,accent,true,Paint.Align.LEFT);
        text(c,status,1234,58,18,testing?0xffffc066:status.equals("CONNECTED")?0xff77dba8:MUTED,true,Paint.Align.RIGHT);
        line(c,0x335b7490,1,42,78,1238,78);
        if(state.scene.equals("idle")){
            float breath=(float)Math.sin(time*.8f);
            stroke(alpha(accent,43),2);c.drawCircle(640,347,164+breath*6,p);c.drawCircle(640,347,204+breath*6,p);
            text(c,"POWERARENA",640,346,104,INK,true,Paint.Align.CENTER);
            text(c,testing?"AWAITING PC TEST COMMAND":demo?"DEMO MODE":"AWAITING MATCH",640,400,28,accent,true,Paint.Align.CENTER);
            text(c,testing?"Run PowerArena-Test.bat on a configured PC":"Select to open settings",640,447,20,MUTED,false,Paint.Align.CENTER);
        }else{
            String map=state.map.replace("de_","").replace('_',' ').toUpperCase(Locale.ROOT);
            text(c,fit(map+"  /  "+state.game.toUpperCase(Locale.ROOT),20,700),640,111,20,MUTED,true,Paint.Align.CENTER);
            float scoreAge=(now-scoreChanged)/1000f;
            scorePanel(c,42,state.ct,oldCt,CT,"COUNTER-TERRORISTS",state.team.equals("CT"),scoreAge,age);
            scorePanel(c,738,state.t,oldT,T,"TERRORISTS",state.team.equals("T"),scoreAge,age);
            round(c,0xdd101b2a,560,185,720,310,16);stroke(alpha(accent,112),2);rect.set(560,185,720,310);c.drawRoundRect(rect,16,16,p);
            text(c,state.scene.startsWith("match_")?"FINAL":"ROUND",640,217,17,MUTED,true,Paint.Align.CENTER);
            int round=testing?Math.max(1,state.round):Math.max(1,state.ct+state.t+(finished()?0:1));
            text(c,Integer.toString(round),640,276,51,INK,true,Paint.Align.CENTER);
            event(c,age,accent);
            for(int i=0;i<state.cards.length;i++)card(c,state.cards[i],i,accent,age);
        }
        text(c,testing?"SIMULATED TEST  •  REAL GSI DISABLED":demo?"SIMULATED DEMO  •  LEFT / RIGHT: SCENE":"LOCAL  •  MATCH ATMOSPHERE",43,686,15,MUTED,true,Paint.Align.LEFT);
        if(diagnostics){
            round(c,0xe3101828,858,14,1112,41,6);
            text(c,String.format(Locale.ROOT,"%.0f FPS / %d TARGET  %.1f ms CPU",measuredFps,governor.target(),drawAverage),
                1099,32,13,INK,true,Paint.Align.RIGHT);
        }
        text(c,"SELECT: SETTINGS    v0.7.0",1236,686,15,MUTED,true,Paint.Align.RIGHT);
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
