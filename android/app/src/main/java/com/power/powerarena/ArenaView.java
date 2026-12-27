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
    private final Paint logoPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Bitmap wordmark;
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
        wordmark=BitmapFactory.decodeResource(getResources(),R.drawable.arena_wordmark);
        setContentDescription("PowerArena match display. Press select for settings.");}
    void configure(String profile,int intensity,boolean diagnostics,boolean demo,boolean testing){
        governor.configure(profile);this.intensity=Math.max(0,Math.min(2,intensity));this.diagnostics=diagnostics;
        this.demo=demo;this.testing=testing;lastFrame=windowStart=0;frames=0;invalidate();
    }
    void running(boolean active){this.active=active;lastFrame=windowStart=0;frames=0;invalidate();}
    void update(ArenaState next,String message){
        if(message.equals(status)&&next.samePresentation(state))return;
        long now=SystemClock.uptimeMillis();
        boolean sourceChanged=!message.equals(status)||!next.map.equals(state.map)||(next.scene.equals("idle")!=state.scene.equals("idle"))||
            (next.broadcast!=null&&state.broadcast!=null&&next.broadcast.session!=state.broadcast.session);
        BroadcastFrame.Cue cue=next.broadcast==null?null:next.broadcast.cue;
        BroadcastFrame.Cue oldCue=state.broadcast==null?null:state.broadcast.cue;
        boolean newCue=cue!=null&&(oldCue==null||oldCue.id!=cue.id);
        boolean sceneChanged=!next.scene.equals(state.scene)||!next.team.equals(state.team)||sourceChanged;
        if(sourceChanged){oldCt=next.ct;oldT=next.t;scoreChanged=now;}
        else if(next.ct!=state.ct||next.t!=state.t){oldCt=state.ct;oldT=state.t;scoreChanged=now;}
        String nextHype=next.broadcast==null?hype.update(next,message):next.broadcast.context;
        boolean spotlight=next.broadcast==null&&!next.mvp.isEmpty()&&!next.mvp.equals(state.mvp);
        if(sceneChanged||newCue||spotlight||(oldCue!=null&&cue==null)){
            oldShade=mix(oldShade,shade,ease((now-changed)/650f));shade=color(next);changed=now;glow=makeGlow(shade);
            eventEnergy=cue==null?CinematicMotion.energy(next.scene,nextHype,spotlight):
                cue.priority>=90?1f:cue.priority>=60?.76f:cue.priority>=40?.50f:.28f;
        }
        if(!next.map.equals(state.map))mapAtmosphere.select(next.map);
        hypeLabel=nextHype;state=next;status=message;invalidate();
    }
    private BroadcastFrame.Cue activeCue(){
        BroadcastFrame.Cue cue=state.broadcast==null?null:state.broadcast.cue;
        return cue!=null&&cue.active(SystemClock.elapsedRealtime())?cue:null;
    }
    private static String visualScene(ArenaState s,BroadcastFrame.Cue cue){
        if(cue==null)return s.scene;
        switch(cue.type){
            case "round_result":case "mvp":case "milestone":return "round_win";
            case "match_final":return s.scene.equals("match_loss")?"match_loss":s.scene.equals("match_draw")?"match_draw":"match_win";
            case "intermission":return "intermission";
            case "map_intro":return "warmup";
            case "round_start":return "live";
            default:return cue.type.startsWith("bomb_")?cue.type:s.scene;
        }
    }
    private static int color(ArenaState s){
        BroadcastFrame.Cue cue=s.broadcast==null?null:s.broadcast.cue;
        if(cue!=null){
            if(cue.type.equals("mvp")||cue.type.equals("milestone"))return 0xffffcc72;
            if(cue.type.equals("round_result"))return cue.sound.equals("ct_win")?CT:T;
            if(cue.type.equals("match_final"))return s.scene.equals("match_loss")?0xffe45a72:0xffc3a2ff;
        }
        if(s.broadcast==null&&!s.mvp.isEmpty())return 0xffffcc72;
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
    private void brand(Canvas c,float x,float y,float width){
        if(wordmark==null)return;
        float height=width*wordmark.getHeight()/wordmark.getWidth();
        rect.set(x,y,x+width,y+height);c.drawBitmap(wordmark,null,rect,logoPaint);
    }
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
    private boolean celebration(BroadcastFrame.Cue cue){
        if(state.broadcast!=null)return cue!=null&&(cue.type.equals("mvp")||cue.type.equals("milestone")||cue.sound.equals("match_win")||
            cue.type.equals("round_result")&&!state.team.isEmpty()&&cue.sound.equals(state.team.equals("CT")?"ct_win":"t_win"));
        return state.scene.equals("round_win")||state.scene.equals("match_win")||!state.mvp.isEmpty();
    }
    private void shader(Canvas c,Shader shader){solid(Color.WHITE);p.setShader(shader);c.drawRect(0,0,1280,720,p);p.setShader(null);}
    private void atmosphere(Canvas c,float time,float age,int accent,BroadcastFrame.Cue cue){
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
        if(age<2.4f&&(state.broadcast==null||cue!=null)){
            int fade=(int)((35+95*eventEnergy)*CinematicMotion.pulse(age,2.4f));
            switch(visualScene(state,cue)){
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
        if(celebration(cue)&&age<5f){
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
        float w=500,y=138,h=192;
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
        if(old!=value&&f<1)text(c,Integer.toString(old),x+w/2,y+151-46*f,112,alpha(INK,(int)(255*(1-f))),true,Paint.Align.CENTER);
        text(c,Integer.toString(value),x+w/2,y+151+(old==value?0:46*(1-f)),112,alpha(INK,old==value?255:(int)(255*f)),true,Paint.Align.CENTER);
        c.restore();
        // Accent corners rather than a regulation-only progress meter.
        line(c,alpha(color,145),2,x+19,y+h-16,x+55,y+h-16);
        line(c,alpha(color,145),2,x+w-55,y+h-16,x+w-19,y+h-16);
    }
    private void event(Canvas c,float age,int accent,BroadcastFrame.Cue cue){
        float f=CinematicMotion.enter(age,.5f),y=390+7*(1-f);
        // Original PowerArena lower-third plate: layered edge, accent stripe and
        // a dedicated stage for verified event graphics, always below the score.
        round(c,0xf0101928,42,y,1238,y+117,12);
        round(c,0xff1c2638,57,y+11,1223,y+105,8);
        fill(c,alpha(accent,235),57,y+11,63,y+105);
        fill(c,alpha(accent,110),73,y+13,1207,y+15);
        String title=BroadcastPresentation.title(state,cue),sub=BroadcastPresentation.detail(state,cue);
        boolean personal=cue!=null&&(cue.type.equals("mvp")||cue.type.equals("milestone"));
        if(state.broadcast==null&&!state.mvp.isEmpty()){personal=true;sub=title+"  /  ROUND MVP";title=state.mvp;}
        if(personal){
            // Original trophy silhouette. No imported game or tournament assets.
            solid(alpha(accent,210));path.reset();path.moveTo(89,y+36);path.lineTo(143,y+36);
            path.lineTo(137,y+62);path.quadTo(116,y+82,95,y+62);path.close();c.drawPath(path,p);
            stroke(alpha(accent,210),3);rect.set(79,y+42,100,y+61);c.drawArc(rect,65,225,false,p);
            rect.set(132,y+42,153,y+61);c.drawArc(rect,-110,225,false,p);
            fill(c,accent,112,y+72,120,y+84);fill(c,accent,99,y+84,133,y+89);
            text(c,fit(title.toUpperCase(Locale.ROOT),46,790),177,y+63,46,INK,true,Paint.Align.LEFT);
            text(c,fit(sub,18,790),178,y+89,18,accent,true,Paint.Align.LEFT);
            text(c,cue!=null&&cue.type.equals("milestone")?"MILESTONE":"MVP",1196,y+72,37,accent,true,Paint.Align.RIGHT);
        }else{
            text(c,fit(title.toUpperCase(Locale.ROOT),51,1080),640,y+66,51,accent,true,Paint.Align.CENTER);
            text(c,fit(sub,19,1080),640,y+93,19,MUTED,true,Paint.Align.CENTER);
        }
        if(cue!=null||state.broadcast==null&&personal){
            float sweep=1134*CinematicMotion.enter(age,1.1f);
            fill(c,alpha(accent,180),73,y+103,73+sweep,y+106);
        }
    }
    private void card(Canvas c,String name,int[] stats,int sampleRound,Loadout kit,int i,int count,int accent){
        float x=count==1?343:42+i*602,y=524,w=594;
        round(c,0xf0101b2b,x,y,x+w,y+130,10);
        fill(c,alpha(accent,175),x+14,y+1,x+w-14,y+3);
        text(c,fit(name.toUpperCase(Locale.ROOT),26,305),x+20,y+31,26,INK,true,Paint.Align.LEFT);
        String status=stats==null?"WAITING FOR STATS":sampleRound<0?"COMPLETED-ROUND STATS":sampleRound==0?"MATCH BASELINE":"VERIFIED THROUGH R"+sampleRound;
        text(c,status,x+w-17,y+29,14,MUTED,true,Paint.Align.RIGHT);
        for(int j=0;j<4;j++){
            float px=x+75+j*148;
            text(c,STAT_LABELS[j],px,y+53,13,MUTED,true,Paint.Align.CENTER);
            text(c,stats==null||stats[j]<0?"—":Integer.toString(stats[j]),px,y+86,32,INK,true,Paint.Align.CENTER);
            if(j<3)line(c,0x335b7490,1,x+148*(j+1),y+42,x+148*(j+1),y+91);
        }
        line(c,0x335b7490,1,x+16,y+96,x+w-16,y+96);
        if(kit!=null){
            text(c,"BUY PHASE",x+20,y+119,13,MUTED,true,Paint.Align.LEFT);
            text(c,fit(kit.primary.isEmpty()?"—":kit.primary,18,220),x+125,y+120,18,accent,true,Paint.Align.LEFT);
            text(c,fit(kit.secondary.isEmpty()?"—":kit.secondary,18,220),x+365,y+120,18,INK,true,Paint.Align.LEFT);
        }else if(stats!=null&&sampleRound>=0&&sampleRound<state.ct+state.t){
            text(c,"LAST VERIFIED SAMPLE  /  AWAITING NEXT BOUNDARY",x+20,y+119,13,MUTED,true,Paint.Align.LEFT);
        }
    }
    private void drawTimeline(Canvas c){
        String history=state.timeline;int n=history.length();
        round(c,0xd9111c2b,42,342,1238,378,7);
        text(c,"ROUND HISTORY",55,365,14,MUTED,true,Paint.Align.LEFT);
        if(n==0){text(c,"NO COMPLETED ROUNDS",640,365,14,MUTED,true,Paint.Align.CENTER);return;}
        int from=Math.max(0,n-32),shown=n-from;float start=198,end=1085,step=(end-start)/shown,bar=Math.min(35,step*.82f);
        for(int i=from;i<n;i++){
            char ch=history.charAt(i);int color=ch=='C'?CT:ch=='T'?T:0xff526071;
            float x=start+(i-from)*step;round(c,alpha(color,ch=='?'?125:230),x,350,x+bar,370,3);
            if(bar>=20&&ch!='?')text(c,ch=='C'?"C":"T",x+bar/2,365,12,0xff0b1522,true,Paint.Align.CENTER);
            if(i>from&&(state.game.equals("competitive")||state.game.equals("premier"))&&(i==12||i==24)){
                line(c,0xffcfdbea,1.5f,x-3,345,x-3,374);
            }
        }
        text(c,from>0?"R"+(from+1)+"–"+n:"GRAY = UNKNOWN",1222,365,12,MUTED,true,Paint.Align.RIGHT);
    }
    /** Hero reveal on high-significance moments. The live scoreboard stays
     * visible above the stage; the regular player panels return after the reveal. */
    private void hero(Canvas c,BroadcastFrame.Cue cue,float age,int accent){
        boolean personal=cue!=null&&cue.type.equals("mvp")||state.broadcast==null&&!state.mvp.isEmpty();
        boolean finale=cue!=null&&cue.type.equals("match_final")||state.broadcast==null&&state.scene.startsWith("match_");
        boolean intro=cue!=null&&cue.type.equals("map_intro")||state.broadcast==null&&state.scene.equals("warmup");
        if(!(personal||finale||intro)||age<0||age>=3.8f)return;
        float enter=CinematicMotion.smooth(age/.42f),exit=CinematicMotion.smooth((age-3.05f)/.75f);
        float y=388+88*(1-enter)+270*exit;
        c.save();c.clipRect(42,382,1238,655);c.translate(0,y);
        round(c,0xff0e1828,42,0,1238,266,12);
        // Angular stage wings, with a solid high-contrast center instead of
        // a fullscreen flash. The original design uses the PowerArena palette.
        path.reset();path.moveTo(42,0);path.lineTo(328,0);path.lineTo(184,266);path.lineTo(42,266);path.close();
        solid(alpha(accent,39));c.drawPath(path,p);
        path.reset();path.moveTo(1238,0);path.lineTo(1018,0);path.lineTo(1146,266);path.lineTo(1238,266);path.close();c.drawPath(path,p);
        line(c,alpha(accent,145),3,59,8,1221,8);
        for(int i=0;i<5;i++){float x=76+24*i;line(c,alpha(accent,65-i*8),2,x,18,x-52,116);}
        String title=personal?(cue!=null?cue.title:state.mvp):intro?BroadcastPresentation.mapName(state.map):BroadcastPresentation.title(state,cue);
        String eyebrow=personal?"ROUND MVP":intro?"MAP INTRODUCTION":"MATCH FINAL";
        text(c,eyebrow,640,57,23,accent,true,Paint.Align.CENTER);
        text(c,fit(title.toUpperCase(Locale.ROOT),75,1100),640,134,75,INK,true,Paint.Align.CENTER);
        if(personal&&cue!=null&&cue.slot>=0&&state.broadcast!=null&&cue.slot<state.broadcast.cards.length){
            BroadcastFrame.Card card=state.broadcast.cards[cue.slot];
            text(c,"ROUND "+cue.round+"  /  VERIFIED MATCH STATISTICS",640,167,17,MUTED,true,Paint.Align.CENTER);
            if(card.stats!=null)for(int j=0;j<4;j++){
                float x=385+j*170;
                text(c,STAT_LABELS[j],x,193,13,MUTED,true,Paint.Align.CENTER);
                text(c,card.stats[j]<0?"—":Integer.toString(card.stats[j]),x,231,34,accent,true,Paint.Align.CENTER);
            }
        }else if(intro){
            text(c,state.game.toUpperCase(Locale.ROOT)+"  /  MATCH PRESENTATION",640,183,21,MUTED,true,Paint.Align.CENTER);
        }else if(finale){
            text(c,state.ct+"  —  "+state.t,640,208,49,accent,true,Paint.Align.CENTER);
        }
        fill(c,alpha(accent,220),60,253,60+1160*enter,258);
        c.restore();
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(0xff060b15);
        float scale=Math.min(getWidth()/1280f,getHeight()/720f);if(scale<=0)return;
        c.save();c.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);c.scale(scale,scale);
        long drawStart=System.nanoTime();long now=SystemClock.uptimeMillis();
        lowPower=governor.target()==20||intensity==0;
        float time=(now-motionStart)/1000f,age=(now-changed)/1000f;
        BroadcastFrame.Cue cue=activeCue();
        if(cue!=null)age=Math.max(0f,(SystemClock.elapsedRealtime()-cue.at)/1000f);
        int accent=mix(oldShade,shade,ease(age/.65f));atmosphere(c,time,age,accent,cue);
        brand(c,42,22,218);
        if(!state.map.isEmpty())text(c,fit(BroadcastPresentation.mapName(state.map)+"  /  "+state.game.toUpperCase(Locale.ROOT),21,640),640,58,21,INK,true,Paint.Align.CENTER);
        text(c,status,1234,58,18,testing?0xffffc066:status.equals("CONNECTED")?0xff77dba8:MUTED,true,Paint.Align.RIGHT);
        line(c,0x335b7490,1,42,78,1238,78);
        if(state.scene.equals("idle")){
            float breath=(float)Math.sin(time*.8f);
            stroke(alpha(accent,43),2);c.drawCircle(640,347,164+breath*6,p);c.drawCircle(640,347,204+breath*6,p);
            brand(c,375,230,530);
            text(c,testing?"AWAITING PC TEST COMMAND":demo?"DEMO MODE":"AWAITING MATCH",640,400,28,accent,true,Paint.Align.CENTER);
            text(c,testing?"Run PowerArena-Lab.bat on a configured PC":"Select to open settings",640,447,20,MUTED,false,Paint.Align.CENTER);
        }else{
            String context=state.broadcast==null?hypeLabel:state.broadcast.context;
            if(!context.isEmpty()){round(c,0xf01a2638,417,92,863,124,7);text(c,fit(context,18,430),640,114,18,accent,true,Paint.Align.CENTER);}
            else text(c,"MATCH SCOREBOARD",640,114,18,MUTED,true,Paint.Align.CENTER);
            float scoreAge=(now-scoreChanged)/1000f;
            scorePanel(c,42,state.ct,oldCt,CT,"COUNTER-TERRORISTS",state.team.equals("CT"),scoreAge);
            scorePanel(c,738,state.t,oldT,T,"TERRORISTS",state.team.equals("T"),scoreAge);
            round(c,0xdd101b2a,560,185,720,310,16);stroke(alpha(accent,112),2);rect.set(560,185,720,310);c.drawRoundRect(rect,16,16,p);
            text(c,BroadcastPresentation.roundLabel(state),640,217,17,MUTED,true,Paint.Align.CENTER);
            int round=testing?Math.max(1,state.round):BroadcastPresentation.roundNumber(state);
            text(c,BroadcastPresentation.roundLabel(state).equals("FINAL")?"GG":Integer.toString(round),640,276,51,INK,true,Paint.Align.CENTER);
            drawTimeline(c);event(c,age,accent,cue);
            if(state.broadcast!=null){
                for(int i=0;i<state.broadcast.cards.length;i++){
                    BroadcastFrame.Card card=state.broadcast.cards[i];
                    card(c,card.name,card.stats,card.round,card.loadout,i,state.broadcast.cards.length,accent);
                }
            }else for(int i=0;i<state.cards.length;i++){
                ArenaState.Card card=state.cards[i];
                card(c,card.name,card.stats,card.stats==null?-1:state.ct+state.t,card.loadout,i,state.cards.length,accent);
            }
            hero(c,cue,age,accent);
        }
        text(c,testing?"SIMULATED TEST  •  REAL GSI DISABLED":demo?"SIMULATED DEMO  •  LEFT / RIGHT: SCENE":"LOCAL  •  MATCH ATMOSPHERE",43,686,15,MUTED,true,Paint.Align.LEFT);
        if(diagnostics){
            round(c,0xe3101828,858,14,1112,41,6);
            text(c,String.format(Locale.ROOT,"%.0f FPS / %d TARGET  %.1f ms CPU",measuredFps,governor.target(),drawAverage),
                1099,32,13,INK,true,Paint.Align.RIGHT);
        }
        text(c,"SELECT: SETTINGS    v0.13.0",1236,686,15,MUTED,true,Paint.Align.RIGHT);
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

