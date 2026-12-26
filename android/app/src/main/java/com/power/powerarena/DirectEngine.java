package com.power.powerarena;

import org.json.JSONObject;
import java.util.Arrays;
import java.util.ArrayDeque;

/** In-memory allowlist. Primary owns scene; secondary only contributes completed-round cards. */
final class DirectEngine {
    private final DirectConfig config;
    interface Clock { long now(); }
    private final Clock clock;
    private final Frame[] frames=new Frame[2], completed=new Frame[2];
    private final boolean[] earned=new boolean[2];
    private final long[] received={-1,-1}, stamps={-1,-1};
    private final int[][] cards=new int[2][];
    private Frame roundKey,lastPublic;
    private long lastPublicAt=-1;
    static final long SCORE_HOLD_MS=90000;
    private final ArrayDeque<String> diagnostics=new ArrayDeque<>();
    private final String[] lastDiagnostic={"",""};
    private final int[] repeated={0,0};
    private final long[] lastDiagnosticAt={0,0};
    private final String[] lastReason={"no authenticated packet","no authenticated packet"};
    private final String[] lastShape={"",""};
    private int mvp=-1;
    private long sceneId;
    private String previous="";
    DirectEngine(DirectConfig config,Clock clock){this.config=config;this.clock=clock;}
    private static JSONObject obj(JSONObject o,String k){JSONObject v=o.optJSONObject(k);return v==null?new JSONObject():v;}
    private static String str(JSONObject o,String k){Object v=o.opt(k);return v instanceof String?(String)v:"";}
    private static long number(JSONObject o,String k,long min,long max){
        Object v=o.opt(k);
        if(!(v instanceof Integer||v instanceof Long))return -1;
        long n=((Number)v).longValue();return n>=min&&n<=max?n:-1;
    }
    private static boolean one(String s,String... values){return Arrays.asList(values).contains(s);}
    private static final class Frame {
        final String map,mode,phase,roundPhase,team,winner,bomb;
        final int round,ct,t;
        final int[] stats;
        Frame(String m,String mo,String p,String rp,String team,String winner,String bomb,int r,int ct,int t,int[] stats){
            map=m;mode=mo;phase=p;roundPhase=rp;this.team=team;this.winner=winner;this.bomb=bomb;round=r;this.ct=ct;this.t=t;this.stats=stats;
        }
        int total(){return ct+t;}
        boolean scoreOnly(){return team.isEmpty();}
        boolean done(){return !scoreOnly()&&(phase.equals("gameover")||one(phase,"live","intermission")&&roundPhase.equals("over"));}
        boolean sameMatch(Frame b){return b!=null&&map.equals(b.map)&&mode.equals(b.mode);}
        boolean sameRound(Frame b){return sameMatch(b)&&round==b.round&&ct==b.ct&&t==b.t&&team.equals(b.team);}
    }
    private static boolean mapName(String map){return map.matches("[a-zA-Z0-9_]{1,48}");}
    private static boolean mapMode(String mode){return one(mode,"competitive","premier","casual","scrimcomp2v2","wingman");}
    private static boolean publicPhase(String phase){return one(phase,"live","intermission","gameover","warmup");}
    private static boolean explicitMenu(JSONObject raw){return str(obj(raw,"player"),"activity").equals("menu");}
    private static Frame neutral(Frame f){return new Frame(f.map,f.mode,f.phase,"","","","",f.round,f.ct,f.t,null);}
    private Frame project(JSONObject raw,String id,boolean primary){
        JSONObject p=obj(raw,"player"),m=obj(raw,"map"),r=obj(raw,"round");
        String team=str(p,"team"), map=str(m,"name"),mode=str(m,"mode"),phase=str(m,"phase"),rp=str(r,"phase");
        String activity=str(p,"activity");
        boolean own=id.equals(str(p,"steamid"))&&one(team,"CT","T")&&activity.equals("playing");
        int rn=(int)number(m,"round",0,250),ct=(int)number(obj(m,"team_ct"),"score",0,250),t=(int)number(obj(m,"team_t"),"score",0,250);
        if(explicitMenu(raw)||!mapName(map)||ct<0||t<0)return null;
        // Some spectator snapshots omit mode/phase. Only reuse metadata for the same
        // recent map; never merge or synthesize score values.
        boolean partialMetadata=false;
        if(primary&&lastPublic!=null&&clock.now()-lastPublicAt<=SCORE_HOLD_MS&&map.equals(lastPublic.map)){
            if(!m.has("mode")){mode=lastPublic.mode;partialMetadata=true;}
            if(!m.has("phase")){phase=lastPublic.phase;partialMetadata=true;}
        }
        if(!mapMode(mode)||!publicPhase(phase))return null;
        if(!own||partialMetadata||rn<0||phase.equals("live")&&!one(rp,"freezetime","live","over")){
            // Public scoreboard is independent of player identity/activity/round phase.
            // Only a token- and provider-authenticated primary may supply this data.
            // Deliberately do not use player data or round/bomb fields here.
            if(!primary||phase.equals("warmup"))return null;
            return new Frame(map,mode,phase,"","","","",rn<0?Math.min(250,ct+t):rn,ct,t,null);
        }
        String winner=rp.equals("over")?str(r,"win_team"):"";
        int[] stats=null;
        if(phase.equals("gameover")||one(phase,"live","intermission")&&rp.equals("over")){
            JSONObject s=obj(p,"match_stats");int[] v=new int[4];String[] keys={"kills","deaths","assists","mvps"};
            boolean valid=number(s,"score",0,9999)>=0;
            for(int i=0;i<4;i++){v[i]=(int)number(s,keys[i],0,9999);valid&=v[i]>=0;}
            if(valid)stats=v;
        }
        // Only globally announced round milestones, never the separate bomb object, site, carrier or timer.
        String bomb=str(r,"bomb");
        if(!("live".equals(phase)&&"live".equals(rp)&&"planted".equals(bomb))&&
           !("over".equals(rp)&&one(bomb,"defused","exploded")))bomb="";
        return new Frame(map,mode,phase,rp,team,winner,bomb,rn,ct,t,stats);
    }
    private boolean fresh(int i,long now){return frames[i]!=null&&received[i]>=0&&now-received[i]<=15000;}
    private void clearCards(){Arrays.fill(cards,null);roundKey=null;mvp=-1;}
    private void clearPublic(){lastPublic=null;lastPublicAt=-1;}
    private boolean canHold(JSONObject raw){
        if(lastPublic==null||explicitMenu(raw))return false;
        JSONObject m=obj(raw,"map");
        String name=str(m,"name"),mode=str(m,"mode"),phase=str(m,"phase");
        if((m.has("name")&&!name.equals(lastPublic.map))||(m.has("mode")&&!mode.equals(lastPublic.mode))||
            (m.has("phase")&&!publicPhase(phase))||phase.equals("warmup")||
            (lastPublic.phase.equals("gameover")&&!phase.isEmpty()&&!phase.equals("gameover")))return false;
        long round=number(m,"round",0,250),ct=number(obj(m,"team_ct"),"score",0,250),t=number(obj(m,"team_t"),"score",0,250);
        return (round<0||round>=lastPublic.round)&&(ct<0||t<0||ct+t>=lastPublic.total());
    }
    // Report only predefined reason codes and field presence, never raw payloads, names, tokens,
    // Steam IDs, scores, locations, weapons, health, or any watched-player information.
    private void note(int slot,JSONObject raw,String reason){
        JSONObject p=obj(raw,"player"),m=obj(raw,"map"),r=obj(raw,"round"),provider=obj(raw,"provider");
        String activity=str(p,"activity"),identity=str(p,"steamid");
        String shape="provider="+(provider.has("steamid")?"present":"missing")+
            " player="+(raw.optJSONObject("player")!=null?"present":"missing")+
            " activity="+(one(activity,"playing","spectating","menu","textinput")?activity:activity.isEmpty()?"missing":"other")+
            " identity="+(identity.isEmpty()?"missing":identity.equals(config.ids[slot])?"own":"other")+
            " map="+(raw.optJSONObject("map")!=null?"present":"missing")+
            " mapName="+(mapName(str(m,"name"))?"valid":"missing/invalid")+
            " mode="+(mapMode(str(m,"mode"))?"valid":"missing/invalid")+
            " mapPhase="+(publicPhase(str(m,"phase"))?"valid":"missing/invalid")+
            " scores="+(number(obj(m,"team_ct"),"score",0,250)>=0&&number(obj(m,"team_t"),"score",0,250)>=0?"valid":"missing/invalid")+
            " mapRound="+(number(m,"round",0,250)>=0?"valid":"missing/invalid")+
            " roundPhase="+(one(str(r,"phase"),"freezetime","live","over")?"valid":"missing/invalid");
        String entry=(slot==0?"primary":"secondary")+" "+reason+" | "+shape;
        lastReason[slot]=reason;lastShape[slot]=shape;
        // Deduplicate separately per source, so interleaved heartbeats do not flood the log.
        if(entry.equals(lastDiagnostic[slot])){repeated[slot]++;lastDiagnosticAt[slot]=clock.now();return;}
        if(!lastDiagnostic[slot].isEmpty()){
            if(diagnostics.size()>=40)diagnostics.removeFirst();
            diagnostics.addLast(lastDiagnostic[slot]+" (x"+repeated[slot]+")");
        }
        lastDiagnostic[slot]=entry;repeated[slot]=1;lastDiagnosticAt[slot]=clock.now();
    }
    synchronized String diagnosticReport(){
        long now=clock.now();StringBuilder b=new StringBuilder("PowerArena 0.8.2 — receiver diagnostics\nNo raw payloads or credentials.\n");
        for(int i=0;i<2;i++)b.append(i==0?"Primary":"Secondary").append(": ").append(lastReason[i])
            .append(" | last accepted packet ").append(received[i]<0?"none":Math.max(0,now-received[i])+" ms ago").append("\n").append(lastShape[i]).append("\n");
        b.append("Last public score age: ").append(lastPublicAt<0?"none":Math.max(0,now-lastPublicAt)+" ms").append("\nRecent packet classifications:\n");
        for(String line:diagnostics)b.append(line).append("\n");
        for(int i=0;i<2;i++)if(!lastDiagnostic[i].isEmpty())b.append(lastDiagnostic[i]).append(" (x").append(repeated[i]).append(", ").append(Math.max(0,now-lastDiagnosticAt[i])).append(" ms ago)\n");
        return b.toString();
    }
    synchronized boolean ingest(int slot,JSONObject raw){
        if(slot<0||slot>1)return false;
        if(!DirectConfig.equal(config.tokens[slot],str(obj(raw,"auth"),"token")))return false;
        JSONObject provider=obj(raw,"provider");
        long stamp=number(provider,"timestamp",1,9999999999L);
        if(number(provider,"appid",730,730)!=730||!config.ids[slot].equals(str(provider,"steamid"))||stamp<0){note(slot,raw,"provider rejected");return false;}
        long now=clock.now();
        if(stamp<stamps[slot]){note(slot,raw,"out of order");return false;}
        Frame old=fresh(slot,now)?frames[slot]:null;
        Frame f=project(raw,config.ids[slot],slot==0);
        if(slot==0){
            if(f!=null&&!f.phase.equals("warmup")){lastPublic=neutral(f);lastPublicAt=now;}
            else if(f!=null||!canHold(raw))clearPublic();
        }
        note(slot,raw,f!=null?(f.scoreOnly()?"public score only":"own player verified"):
            (explicitMenu(raw)?"menu":slot==0&&lastPublic!=null?"incomplete — last known score":"no valid public score"));
        stamps[slot]=stamp;received[slot]=now;
        if(old==null||f==null||!old.sameMatch(f)||old.scoreOnly()!=f.scoreOnly()||f.total()<old.total()||f.round<old.round||
            f.phase.equals("warmup")&&!old.phase.equals("warmup")){
            completed[slot]=null;earned[slot]=false;
            if(slot==0){clearCards();if(frames[0]!=null){completed[1]=null;earned[1]=false;}}
        }
        frames[slot]=f;
        if(f!=null&&f.done()&&f.stats!=null){
            Frame prev=completed[slot];
            boolean gain=prev!=null&&prev.sameMatch(f)&&f.total()==prev.total()+1&&f.stats[3]==prev.stats[3]+1;
            if(prev!=null&&prev.sameRound(f))gain=earned[slot];
            completed[slot]=f;earned[slot]=gain;
        }
        capture(now);return true;
    }
    private void capture(long now){
        if(!fresh(0,now)||!frames[0].done())return;
        Frame main=frames[0];
        if(!main.sameRound(roundKey)){clearCards();roundKey=main;}
        for(int i=0;i<2;i++){
            if(i==1&&!config.shared)continue;
            Frame f=frames[i],last=completed[i];
            if(fresh(i,now)&&f.done()&&main.sameRound(f)&&last!=null&&main.sameRound(last)){
                cards[i]=last.stats.clone();if(earned[i]&&mvp<0)mvp=i;
            }
        }
    }
    synchronized ArenaState snapshot(){
        long now=clock.now(); Frame f=fresh(0,now)?frames[0]:null;
        if(f==null){clearCards();if(frames[0]!=null){frames[0]=null;completed[0]=null;earned[0]=false;completed[1]=null;earned[1]=false;}}
        boolean held=f==null&&lastPublic!=null&&lastPublicAt>=0&&now-lastPublicAt<=SCORE_HOLD_MS;
        if(!held&&lastPublicAt>=0&&now-lastPublicAt>SCORE_HOLD_MS)clearPublic();
        if(held)f=lastPublic;
        String scene="idle";
        if(f!=null){
            if(held)scene="stale_score";
            else if(f.scoreOnly())scene="spectator";
            else if(f.phase.equals("warmup"))scene="warmup";
            else if(f.phase.equals("gameover")){
                int own=f.team.equals("CT")?f.ct:f.t,other=f.team.equals("CT")?f.t:f.ct;
                scene=own>other?"match_win":own<other?"match_loss":"match_draw";
            }else if(f.phase.equals("intermission"))scene="intermission";
            else if(f.bomb.equals("defused"))scene="bomb_defused";
            else if(f.bomb.equals("exploded"))scene="bomb_exploded";
            else if(f.bomb.equals("planted"))scene="bomb_planted";
            else if(f.roundPhase.equals("over"))scene=f.winner.equals(f.team)?"round_win":one(f.winner,"CT","T")?"round_loss":"round_over";
            else scene=f.roundPhase.equals("freezetime")?"freeze":"live";
        }
        String name=f!=null&&f.done()&&mvp>=0?config.names[mvp]:"";
        String key=scene+(f==null?"":":"+f.map+":"+f.mode+":"+f.total()+":"+f.team)+":"+name;
        if(!key.equals(previous)){sceneId++;previous=key;}
        if(f==null)return new ArenaState("idle",sceneId,"","","",0,0,0,"",new ArenaState.Card[0]);
        if(f.scoreOnly())return new ArenaState(scene,sceneId,f.map,f.mode,"",f.ct,f.t,f.round,"",new ArenaState.Card[0]);
        ArenaState.Card[] out=new ArenaState.Card[2];
        for(int i=0;i<2;i++)out[i]=new ArenaState.Card(config.names[i],scene.equals("warmup")||cards[i]==null?null:cards[i].clone());
        return new ArenaState(scene,sceneId,f.map,f.mode,f.team,f.ct,f.t,f.round,name,out);
    }
    synchronized boolean receiving(int slot){return received[slot]>=0&&clock.now()-received[slot]<=15000;}
}
