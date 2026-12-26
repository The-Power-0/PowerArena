package com.power.powerarena;

import org.json.JSONObject;
import java.util.ArrayDeque;
import java.util.Arrays;

/** In-memory allowlist. Primary owns scene; secondary only contributes completed-round cards. */
final class DirectEngine {
    private final DirectConfig config;
    interface Clock { long now(); }
    private final Clock clock;
    private final Frame[] frames=new Frame[2], completed=new Frame[2];
    private final Frame[] ownAnchor=new Frame[2], pairedMvp=new Frame[2];
    private final long[] ownAt={-1,-1}, pairedAt={-1,-1};
    private final long[] pairedSamples={0,0};
    private final boolean[] earned=new boolean[2];
    private final long[] received={-1,-1}, stamps={-1,-1};
    private Frame lastPublic;
    private final MatchTimeline timeline=new MatchTimeline();
    private final MatchDirector director;
    private final long[] acceptedPackets={0,0},ownPackets={0,0},boundaryPackets={0,0},scoreOnlyPackets={0,0};
    private long regressedPackets;
    private final long[] intervalSum={0,0},intervalCount={0,0},maxInterval={0,0};
    private final long[] resetCandidateAt={-1,-1};
    private final Frame[] loadoutKey=new Frame[2];
    private final Loadout[] loadouts=new Loadout[2];
    private long lastPublicAt=-1;
    static final long SCORE_HOLD_MS=90000;
    private final ArrayDeque<String> diagnostics=new ArrayDeque<>();
    private final String[] lastDiagnostic={"",""};
    private final int[] repeated={0,0};
    private final long[] lastDiagnosticAt={0,0};
    private final String[] lastReason={"no authenticated packet","no authenticated packet"};
    private final String[] lastShape={"",""};
    private long sceneId;
    private int mvpSlot=-1;
    synchronized int mvpSlot(){return mvpSlot;}
    private String previous="";
    DirectEngine(DirectConfig config,Clock clock){this.config=config;this.clock=clock;director=new MatchDirector(config);}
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
        boolean samePublicScore(Frame b){return sameMatch(b)&&ct==b.ct&&t==b.t;}
        boolean sameScore(Frame b){return samePublicScore(b)&&team.equals(b.team);}
        boolean statsBoundary(){return !scoreOnly()&&(done()||phase.equals("live")&&roundPhase.equals("freezetime"));}
    }
    private static boolean mapName(String map){return map.matches("[a-zA-Z0-9_]{1,48}");}
    private static boolean mapMode(String mode){return one(mode,"competitive","premier","casual","scrimcomp2v2","wingman");}
    private static boolean publicPhase(String phase){return one(phase,"live","intermission","gameover","warmup","halftime");}
    private static boolean explicitMenu(JSONObject raw){return str(obj(raw,"player"),"activity").equals("menu");}
    private static Frame neutral(Frame f){return new Frame(f.map,f.mode,f.phase,"","","","",f.round,f.ct,f.t,null);}
    private Frame project(JSONObject raw,String id,boolean primary){
        JSONObject p=obj(raw,"player"),m=obj(raw,"map"),r=obj(raw,"round");
        String team=str(p,"team"), map=str(m,"name"),mode=str(m,"mode"),phase=str(m,"phase"),rp=str(r,"phase");
        String activity=str(p,"activity");
        boolean own=id.equals(str(p,"steamid"))&&one(team,"CT","T")&&(one(activity,"playing","textinput","")||
            activity.equals("spectating")&&(phase.equals("gameover")||one(phase,"live","intermission","halftime")&&one(rp,"over","freezetime")));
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
        if(phase.equals("halftime"))phase="intermission";
        if(!own||partialMetadata||phase.equals("live")&&!one(rp,"freezetime","live","over")){
            // Public scoreboard is independent of player identity/activity/round phase.
            // Only the token- and provider-authenticated primary supplies display data.
            // Deliberately do not use player data or round/bomb fields here.
            return new Frame(map,mode,phase,"","","","",rn<0?Math.min(250,ct+t):rn,ct,t,null);
        }
        String winner=rp.equals("over")?str(r,"win_team"):"";
        // Freeze time occurs before gameplay resumes and is a second opportunity to
        // sample the previous completed round from each authenticated own player.
        boolean boundary=phase.equals("gameover")||one(phase,"live","intermission")&&rp.equals("over")||
            phase.equals("live")&&rp.equals("freezetime");
        int[] stats=boundary?readStats(p):null;
        // Only globally announced round milestones, never the separate bomb object, site, carrier or timer.
        String bomb=str(r,"bomb");
        if(!("live".equals(phase)&&"live".equals(rp)&&"planted".equals(bomb))&&
           !("over".equals(rp)&&one(bomb,"defused","exploded")))bomb="";
        return new Frame(map,mode,phase,rp,team,winner,bomb,rn<0?Math.min(250,ct+t):rn,ct,t,stats);
    }
    private static int[] readStats(JSONObject player){
        JSONObject stats=obj(player,"match_stats");String[] keys={"kills","deaths","assists","mvps"};
        int[] v=new int[4];boolean any=false;
        for(int i=0;i<4;i++){v[i]=(int)number(stats,keys[i],0,9999);any|=v[i]>=0;}
        // Missing independent fields are not zeros; the UI renders a dash.
        return any?v:null;
    }
    private boolean fresh(int i,long now){return frames[i]!=null&&received[i]>=0&&now-received[i]<=15000;}
    private void clearSample(int i){completed[i]=null;earned[i]=false;loadoutKey[i]=null;loadouts[i]=null;ownAnchor[i]=null;ownAt[i]=-1;pairedMvp[i]=pairedMvp[1-i]=null;pairedAt[i]=pairedAt[1-i]=-1;}
    private void clearSamples(){clearSample(0);clearSample(1);}
    private void clearPublic(){lastPublic=null;lastPublicAt=-1;timeline.clear();}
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
        int[] ownStats=identity.equals(config.ids[slot])?readStats(p):null;
        int validStats=0;if(ownStats!=null)for(int v:ownStats)if(v>=0)validStats++;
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
            " roundPhase="+(one(str(r,"phase"),"freezetime","live","over")?"valid":"missing/invalid")+
            " ownMatchStatsFields="+validStats+"/4"+
            " ownWeapons="+(identity.equals(config.ids[slot])&&p.optJSONObject("weapons")!=null?"present":"missing");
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
        long now=clock.now();StringBuilder b=new StringBuilder("PowerArena 0.14.1 — receiver diagnostics\nNo raw payloads or credentials.\n");
        for(int i=0;i<2;i++)b.append(i==0?"Primary":"Secondary").append(": ").append(lastReason[i])
            .append(" | last accepted packet ").append(received[i]<0?"none":Math.max(0,now-received[i])+" ms ago").append("\n").append(lastShape[i]).append("\n");
        b.append("Verified boundary samples: primary=").append(completed[0]!=null?"available":"waiting").append(", secondary=").append(completed[1]!=null?"available":"waiting").append("\n");
        b.append("Last public score age: ").append(lastPublicAt<0?"none":Math.max(0,now-lastPublicAt)+" ms").append("\nRecent packet classifications:\n");
        for(String line:diagnostics)b.append(line).append("\n");
        for(int i=0;i<2;i++)if(!lastDiagnostic[i].isEmpty())b.append(lastDiagnostic[i]).append(" (x").append(repeated[i]).append(", ").append(Math.max(0,now-lastDiagnosticAt[i])).append(" ms ago)\n");
        b.append("\nEvent Laboratory (counts only):\n");
        for(int i=0;i<2;i++)b.append(i==0?"Primary":"Secondary").append(" accepted=").append(acceptedPackets[i])
            .append(" own=").append(ownPackets[i]).append(" score-only=").append(scoreOnlyPackets[i])
            .append(" boundary samples=").append(boundaryPackets[i]).append(" paired MVP observations=").append(pairedSamples[i])
            .append(" avg gap ms=").append(intervalCount[i]==0?0:intervalSum[i]/intervalCount[i])
            .append(" max gap ms=").append(maxInterval[i]).append("\n");
        b.append("Ignored score regressions: ").append(regressedPackets).append("\n").append(director.report());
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
        // A late full packet may arrive in the same provider timestamp second. Do not let
        // a nonzero score rollback rebuild the match or replay production cues.
        Frame anchor=slot==0?lastPublic:old;
        if(f!=null&&anchor!=null&&f.sameMatch(anchor)&&anchor.phase.equals("gameover")&&
            !f.phase.equals("gameover")&&!f.phase.equals("warmup")&&f.total()>0){
            regressedPackets++;note(slot,raw,"terminal phase regression ignored");return false;
        }
        if(f!=null&&anchor!=null&&f.sameMatch(anchor)&&f.total()<anchor.total()&&
            !f.phase.equals("warmup")&&!anchor.phase.equals("gameover")){
            // Same-map restart without a warmup may be real, but one zero-score
            // heartbeat is insufficient. Require two distinct own freeze samples.
            boolean candidate=f.total()==0&&!f.scoreOnly()&&f.roundPhase.equals("freezetime")&&f.round==0;
            long first=resetCandidateAt[slot];
            if(!candidate||first<0||now-first<250||now-first>5000){
                if(candidate&&(first<0||now-first>5000))resetCandidateAt[slot]=now;
                else if(!candidate)resetCandidateAt[slot]=-1;
                regressedPackets++;note(slot,raw,"score regression ignored");return false;
            }
        }
        resetCandidateAt[slot]=-1;
        if(received[slot]>=0&&now>=received[slot]){
            long delta=now-received[slot];intervalSum[slot]+=delta;intervalCount[slot]++;
            maxInterval[slot]=Math.max(maxInterval[slot],delta);
        }
        acceptedPackets[slot]++;
        if(f!=null){if(f.scoreOnly())scoreOnlyPackets[slot]++;else ownPackets[slot]++;
            if(f.stats!=null)boundaryPackets[slot]++;}

        if(slot==0){
            if(f!=null&&!f.phase.equals("warmup")){
                lastPublic=neutral(f);lastPublicAt=now;
                timeline.update(f.map,f.mode,f.phase,f.team,f.ct,f.t,f.winner,obj(raw,"map").optJSONObject("round_wins"));
            }
            else if(f!=null||!canHold(raw))clearPublic();
        }
        note(slot,raw,f!=null?(f.scoreOnly()?"public score only":f.stats!=null?"own completed stats captured":f.statsBoundary()?"own boundary — stats missing":"own player verified"):
            (explicitMenu(raw)?"menu":slot==0&&lastPublic!=null?"incomplete — last known score":"no valid public score"));
        stamps[slot]=stamp;received[slot]=now;
        boolean discontinuity=old==null||f==null||!old.sameMatch(f)||f.total()<old.total()||
            (old.phase.equals("gameover")&&!f.phase.equals("gameover"))||
            f.phase.equals("warmup")&&!old.phase.equals("warmup");
        if(discontinuity){
            clearSample(slot);
            if(slot==0&&frames[0]!=null)clearSample(1);
        }
        frames[slot]=f;
        if(f!=null&&!f.scoreOnly()){ownAnchor[slot]=f;ownAt[slot]=now;}
        if(str(obj(raw,"player"),"activity").equals("spectating")){loadoutKey[slot]=null;loadouts[slot]=null;}
        if(f!=null&&!f.scoreOnly()&&f.phase.equals("live")&&f.roundPhase.equals("freezetime")&&!str(obj(raw,"player"),"activity").equals("spectating")){
            Loadout value=Loadout.read(obj(raw,"player").optJSONObject("weapons"));
            if(value!=null){loadoutKey[slot]=f;loadouts[slot]=value;}
        }
        if(f!=null&&f.statsBoundary()&&f.stats!=null){
            Frame prev=completed[slot];
            boolean gain=prev!=null&&prev.sameMatch(f)&&prev.team.equals(f.team)&&f.total()==prev.total()+1&&
                prev.stats[3]>=0&&f.stats[3]==prev.stats[3]+1;
            if(prev!=null&&prev.sameScore(f))gain=earned[slot]&&prev.stats[3]>=0&&prev.stats[3]==f.stats[3];
            completed[slot]=f;earned[slot]=gain;
        }
        // Only completed counters for the two configured accounts may cross the
        // spectator display boundary. No watched-player loadout or combat state.
        rememberPairedMvp(slot,raw,f,now);
        ArenaState projected=baseSnapshot();
        Frame main=fresh(0,now)?frames[0]:lastPublic;
        int[][] samples=new int[2][];int[] observed={-1,-1};
        if(main!=null&&!projected.scene.equals("stale_score")){
            for(int i=0;i<2;i++){
                Frame sample=productionSample(i,main,now);if(sample!=null)samples[i]=sample.stats;
                Frame cross=pairedMvp[i];
                if(config.shared&&cross!=null&&now-pairedAt[i]<=15000&&fresh(1-i,now)&&
                    main.samePublicScore(cross)&&main.samePublicScore(frames[1-i])&&
                    Math.abs(main.round-cross.round)<=1&&trustedPair(cross,now))observed[i]=cross.stats[3];
            }
        }
        director.accept(projected,main==null?"":main.phase,timeline.reason(projected.ct+projected.t),samples,observed,now,slot==0);
        return true;
    }
    // A previous own identity is usable only within the same or immediately following
    // completed score, on the same map and within a bounded round-length window.
    private boolean anchored(int slot,Frame f,long now){
        Frame a=ownAnchor[slot];
        return a!=null&&ownAt[slot]>=0&&now-ownAt[slot]<=180000&&a.sameMatch(f)&&
            f.ct>=a.ct&&f.t>=a.t&&f.total()-a.total()<=1;
    }
    private boolean trustedPair(Frame f,long now){
        return config.shared&&anchored(0,f,now)&&anchored(1,f,now)&&
            f.team.equals(ownAnchor[0].team)&&f.team.equals(ownAnchor[1].team);
    }
    private Frame productionSample(int slot,Frame main,long now){
        if(!main.scoreOnly())return matchingSample(slot,main,now);
        if(slot==1&&!config.shared||!fresh(slot,now)||main.phase.equals("warmup"))return null;
        Frame current=frames[slot],sample=completed[slot];
        if(sample==null||!main.samePublicScore(sample)||!main.samePublicScore(current)||
            Math.abs(main.round-sample.round)>1||!anchored(slot,sample,now))return null;
        if(slot==1&&!trustedPair(sample,now))return null;
        if(!current.scoreOnly()&&!sample.team.equals(current.team))return null;
        return sample;
    }
    private void rememberPairedMvp(int source,JSONObject raw,Frame f,long now){
        if(!config.shared||f==null||!f.scoreOnly())return;
        JSONObject p=obj(raw,"player"),m=obj(raw,"map"),r=obj(raw,"round");
        int target=1-source;String activity=str(p,"activity"),team=str(p,"team"),rp=str(r,"phase");
        if(!config.ids[target].equals(str(p,"steamid"))||!one(team,"CT","T")||
            !one(activity,"playing","spectating","textinput","")||!mapMode(str(m,"mode"))||!publicPhase(str(m,"phase"))||
            !(f.phase.equals("gameover")||one(f.phase,"live","intermission")&&one(rp,"over","freezetime")))return;
        int value=(int)number(obj(p,"match_stats"),"mvps",0,9999);if(value<0)return;
        Frame observation=new Frame(f.map,f.mode,f.phase,rp,team,"","",f.round,f.ct,f.t,new int[]{-1,-1,-1,value});
        if(!trustedPair(observation,now))return;
        Frame old=pairedMvp[target];
        if(old!=null&&old.samePublicScore(observation)&&value<old.stats[3])return;
        pairedMvp[target]=observation;pairedAt[target]=now;pairedSamples[target]++;
    }
    synchronized BroadcastFrame.Cue[] takeCues(){return director.drain();}
    private Frame matchingSample(int slot,Frame main,long now){
        if(slot==1&&!config.shared||!fresh(slot,now)||main.scoreOnly()||main.phase.equals("warmup"))return null;
        Frame current=frames[slot],sample=completed[slot];
        if(sample==null||!main.sameScore(sample)||!main.sameMatch(current)||main.ct!=current.ct||main.t!=current.t||Math.abs(main.round-sample.round)>1)return null;
        // A verified completed snapshot can survive a later spectator packet, but never
        // use that packet's team or stats; a verified conflicting side must hide the card.
        if(!current.scoreOnly()&&!main.team.equals(current.team))return null;
        return sample;
    }
    private Loadout matchingLoadout(int slot,Frame main,long now){
        if(slot==1&&!config.shared||!fresh(slot,now)||main.scoreOnly()||!main.phase.equals("live")||
            !one(main.roundPhase,"freezetime","live"))return null;
        Frame current=frames[slot],key=loadoutKey[slot];
        if(key==null||current.scoreOnly()||!main.sameScore(current)||!main.sameScore(key)||
            Math.abs(main.round-key.round)>1)return null;
        return loadouts[slot];
    }
    synchronized ArenaState snapshot(){ArenaState s=baseSnapshot();return s.withBroadcast(director.frame(s,clock.now()));}
    private ArenaState baseSnapshot(){
        long now=clock.now(); Frame f=fresh(0,now)?frames[0]:null;
        if(f==null&&frames[0]!=null){frames[0]=null;clearSamples();}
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
        Frame[] matches=new Frame[2];String name="";mvpSlot=-1;
        if(f!=null&&!f.scoreOnly()){
            for(int i=0;i<2;i++){
                matches[i]=matchingSample(i,f,now);
                if(name.isEmpty()&&f.done()&&matches[i]!=null&&matches[i].done()&&matches[i].round==f.round&&earned[i]){name=config.names[i];mvpSlot=i;}
            }
        }
        String key=scene+(f==null?"":":"+f.map+":"+f.mode+":"+f.total()+":"+f.team)+":"+name;
        if(!key.equals(previous)){sceneId++;previous=key;}
        if(f==null)return new ArenaState("idle",sceneId,"","","",0,0,0,"",new ArenaState.Card[0]);
        if(f.scoreOnly())return new ArenaState(scene,sceneId,f.map,f.mode,"",f.ct,f.t,f.round,"",new ArenaState.Card[0],timeline.history());
        ArenaState.Card[] out=new ArenaState.Card[config.shared?2:1];
        for(int i=0;i<out.length;i++)out[i]=new ArenaState.Card(config.names[i],matches[i]==null?null:matches[i].stats.clone(),matchingLoadout(i,f,now));
        return new ArenaState(scene,sceneId,f.map,f.mode,f.team,f.ct,f.t,f.round,name,out,timeline.history());
    }
    synchronized boolean receiving(int slot){return received[slot]>=0&&clock.now()-received[slot]<=15000;}
}

