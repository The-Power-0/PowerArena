package com.power.powerarena;

import java.util.*;

/** Ingress-driven human-facing match events. No raw packets, no spectator-only data,
 * no extrapolated clocks or combat events. A journal entry is emitted at most once.
 */
final class MatchDirector {
    private final DirectConfig config;
    private final CompletedLedger[] ledger={new CompletedLedger(),new CompletedLedger()};
    private final CompletedLedger[] mvpLedger={new CompletedLedger(),new CompletedLedger()};
    private final Set<String> emitted=new HashSet<>();
    private final ArrayDeque<BroadcastFrame.Cue> newCues=new ArrayDeque<>();
    private final Map<String,Integer> counts=new TreeMap<>();
    private String map="",mode="",phase="",scene="";
    private int total=-1,pending=-1,lastOwnTotal=-1;
    private String lastOwnScene="",lastOwnTeam="";
    private long lastOwnAt=-1,finalAt=-1;
    private boolean finalPersonal;
    private long session,serial,lastAt=-1,scoreAt=-1;
    private BroadcastFrame.Cue featured;
    private int gaps,joins,conflicts;
    MatchDirector(DirectConfig cfg){config=cfg;}
    private void reset(){
        map=mode=phase=scene=lastOwnScene=lastOwnTeam="";total=pending=lastOwnTotal=-1;lastAt=scoreAt=lastOwnAt=finalAt=-1;featured=null;finalPersonal=false;
        emitted.clear();newCues.clear();for(CompletedLedger l:ledger)l.clear();for(CompletedLedger l:mvpLedger)l.clear();
    }
    private void emit(long now,String key,String type,String title,String detail,String sound,int priority,long duration,int slot,int round){
        if(!emitted.add(key))return;
        BroadcastFrame.Cue cue=new BroadcastFrame.Cue(++serial,now,duration,type,title,detail,sound,priority,slot,round);
        if(newCues.size()==24)newCues.removeFirst();newCues.addLast(cue);
        Integer count=counts.get(type);counts.put(type,count==null?1:count+1);
        if(featured==null||!featured.active(now)||cue.priority>=featured.priority)featured=cue;
    }
    BroadcastFrame.Cue[] drain(){BroadcastFrame.Cue[] out=newCues.toArray(new BroadcastFrame.Cue[0]);newCues.clear();return out;}
    private static boolean completed(ArenaState s){return s.scene.startsWith("round_")||s.scene.startsWith("match_")||
        s.scene.equals("bomb_defused")||s.scene.equals("bomb_exploded");}
    private static boolean verified(ArenaState s){return !s.team.isEmpty()&&!ArenaState.scoreOnly(s.scene);}
    private static String winner(ArenaState s,int n){
        if(n<=0||n>s.timeline.length())return "";
        char c=s.timeline.charAt(n-1);return c=='C'?"CT":c=='T'?"T":"";
    }
    void accept(ArenaState s,String nextPhase,String reason,int[][] samples,long now,boolean primaryPacket){
        accept(s,nextPhase,reason,samples,new int[]{-1,-1},now,primaryPacket);
    }
    void accept(ArenaState s,String nextPhase,String reason,int[][] samples,int[] observed,long now,boolean primaryPacket){
        if(s.scene.equals("idle")){if(total>=0)reset();return;}
        if(s.scene.equals("stale_score")){featured=null;return;}
        int next=s.ct+s.t;
        boolean newSession=total<0||!map.equals(s.map)||!mode.equals(s.game)||next<total||
            (nextPhase.equals("warmup")&&!phase.equals("warmup"))||
            (phase.equals("gameover")&&!nextPhase.equals("gameover"));
        if(newSession){
            reset();session++;joins++;map=s.map;mode=s.game;total=next;phase=nextPhase;scene=s.scene;if(primaryPacket)lastAt=now;scoreAt=-1;
            // A mid-match join establishes a baseline, not a replay of historical rounds.
            if(next==0&&(nextPhase.equals("warmup")||s.scene.equals("freeze")))
                emit(now,"intro","map_intro","MATCH INITIALIZING","MAP INTRODUCTION","map_intro",45,5500,-1,0);
            capture(samples,next);rememberOwn(s,next,now);
            return;
        }
        boolean reconnect=primaryPacket&&lastAt>=0&&now-lastAt>15000;
        if(reconnect){gaps++;pending=-1;featured=null;scoreAt=lastOwnAt=-1;lastOwnScene=lastOwnTeam="";lastOwnTotal=-1;for(CompletedLedger l:ledger)l.clear();for(CompletedLedger l:mvpLedger)l.clear();}
        if(next>total){
            if(!reconnect&&next==total+1){pending=next;scoreAt=now;}
            else{gaps++;pending=-1;scoreAt=-1;}
        }
        // A later authoritative round history can confirm the just-completed round even while
        // the primary is watching another player. Never play backfilled historical outcomes.
        String side=winner(s,next);
        if(!reconnect&&pending==next&&scoreAt>=0&&now-scoreAt<=6000&&!side.isEmpty()){
            String title=side.equals("CT")?"CT ROUND WIN":"T ROUND WIN";
            String detail="ROUND "+next+(reason.isEmpty()?"":"  /  "+reason);
            emit(now,"result:"+next,"round_result",title,detail,side.equals("CT")?"ct_win":"t_win",60,4500,-1,next);
            // Terminal objectives are attached to the confirmed completed round,
            // not to an ambiguous pre-score round-over packet.
            String terminal=reason.equals("DEFUSE")?"bomb_defused":reason.equals("BOMB EXPLOSION")?"bomb_exploded":
                verified(s)&&(s.scene.equals("bomb_defused")||s.scene.equals("bomb_exploded"))?s.scene:"";
            if(!terminal.isEmpty())emit(now,terminal+":"+next,terminal,terminal.equals("bomb_defused")?"BOMB DEFUSED":"BOMB EXPLODED",
                "PUBLIC ROUND OBJECTIVE",terminal,55,3500,-1,next);
            pending=-1;
        }
        if(!reconnect){
            if(nextPhase.equals("gameover")&&!phase.equals("gameover")){
                finalAt=now;finalPersonal=verified(s)&&s.scene.startsWith("match_");
                emit(now,"final","match_final",finalPersonal?personalFinal(s):publicFinal(s),"FINAL RESULT",
                    finalPersonal?s.scene:"",100,10000,-1,next);
            }else if(nextPhase.equals("gameover")&&finalAt>=0&&now-finalAt<=10000&&!finalPersonal&&verified(s)&&s.scene.startsWith("match_")){
                // Upgrade a neutral public final once when the configured player
                // identity returns; the earlier neutral cue had no personal anthem.
                finalPersonal=true;
                emit(now,"final_personal","match_final",personalFinal(s),"FINAL RESULT / VERIFIED SIDE",s.scene,100,8000,-1,next);
            }else if(nextPhase.equals("intermission")&&!phase.equals("intermission"))
                emit(now,"intermission:"+next,"intermission","INTERMISSION","SIDE SWITCH / BREAK","intermission",75,6500,-1,next);
            if(verified(s)){
                if(primaryPacket&&!lastOwnTeam.isEmpty()&&!lastOwnTeam.equals(s.team)&&
                    (s.scene.equals("freeze")||s.scene.equals("intermission")))
                    emit(now,"side:"+next+":"+s.team,"side_switch",s.team+" SIDE","VERIFIED TEAM CHANGE",
                        s.team.equals("CT")?"side_switch_ct":"side_switch_t",80,3500,-1,next);
                if(primaryPacket&&s.scene.equals("freeze")&&next==11&&
                    (s.game.equals("competitive")||s.game.equals("premier")))
                    emit(now,"last_half","last_round_half","ROUND 12","REGULATION HALF","last_round_half",50,3000,-1,next+1);
                if(s.scene.equals("live")&&lastOwnScene.equals("freeze")&&next==lastOwnTotal&&lastOwnAt>=0&&now-lastOwnAt<=15000){
                    if(featured!=null&&featured.round<=next)featured=null;
                    emit(now,"start:"+next,"round_start","ROUND "+(next+1),"PLAY IS LIVE","round_start",25,2300,-1,next+1);
                }
                if(s.scene.equals("bomb_planted")&&!s.scene.equals(scene))
                    emit(now,"bomb_planted:"+(next+1),"bomb_planted","BOMB PLANTED","PUBLIC ROUND OBJECTIVE",
                        "bomb_planted",42,3500,-1,next+1);
            }
        }
        capture(samples,next);
        // Observed paired-player counters are MVP-only and must represent exactly
        // one increment from a verified adjacent own baseline. Never poison cards.
        if(!reconnect&&scoreAt>=0&&now-scoreAt<=12000&&observed!=null){
            for(int i=0;i<slots();i++)if(mvpLedger[i].validatesObservedMvp(next,observed[i]))
                mvpLedger[i].capture(next,new int[]{-1,-1,-1,observed[i]});
        }
        // Only a contiguous previous completed-round counter can establish an MVP.
        // A late freeze-time sample still belongs to the completed round, not the new one.
        if(!reconnect&&next>0&&scoreAt>=0&&now-scoreAt<=12000&&(completed(s)||s.scene.equals("freeze")||s.scene.equals("spectator"))){
            int mvp=-1,mvpCount=0;
            for(int i=0;i<slots();i++)if(mvpLedger[i].round()==next&&mvpLedger[i].delta(3)==1){mvp=i;mvpCount++;}
            if(mvpCount>1){if(emitted.add("conflict:"+next))conflicts++;}
            else if(mvpCount==1)emit(now,"mvp:"+next,"mvp",config.names[mvp],"ROUND "+next+"  /  MOST VALUABLE PLAYER",
                mvp==0?"mvp_primary":"mvp_secondary",90,6500,mvp,next);
            if(mvpCount==0){
                for(int i=0;i<slots();i++)if(ledger[i].round()==next&&ledger[i].delta(0)>=5){
                    int n=ledger[i].delta(0);
                    emit(now,"kills:"+next+":"+i,"milestone",config.names[i],n+" VERIFIED KILLS  /  ROUND "+next,"player_milestone",70,4300,i,next);
                }
            }
        }
        total=next;phase=nextPhase;scene=s.scene;if(primaryPacket){lastAt=now;rememberOwn(s,next,now);}
    }
    private void rememberOwn(ArenaState s,int next,long now){
        if(verified(s)){lastOwnScene=s.scene;lastOwnTeam=s.team;lastOwnTotal=next;lastOwnAt=now;}
    }
    static String publicFinal(ArenaState s){return s.ct>s.t?"CT MATCH VICTORY":s.t>s.ct?"T MATCH VICTORY":"MATCH DRAW";}
    private static String personalFinal(ArenaState s){return s.scene.equals("match_win")?"MATCH VICTORY":s.scene.equals("match_loss")?"MATCH COMPLETE":"MATCH DRAW";}
    private int slots(){return config.shared?2:1;}
    private void capture(int[][] samples,int next){
        if(samples==null)return;
        for(int i=0;i<slots();i++){ledger[i].capture(next,samples[i]);mvpLedger[i].capture(next,samples[i]);}
    }
    static String context(ArenaState s,String phase){
        if(phase.equals("gameover"))return "FINAL SCORE";
        if(phase.equals("intermission"))return "INTERMISSION";
        if(phase.equals("warmup"))return "WARMUP";
        if(s.game.equals("competitive")||s.game.equals("premier")){
            if(s.ct>=12&&s.t>=12)return s.ct+s.t>24?"POST-REGULATION":"REGULATION TIED";
            if(Math.max(s.ct,s.t)==12&&Math.min(s.ct,s.t)<12)return "REGULATION POINT";
        }
        int n=s.timeline.length(),run=0;char last=n>0?s.timeline.charAt(n-1):'?';
        if(last=='C'||last=='T')for(int j=n-1;j>=0&&s.timeline.charAt(j)==last;j--)run++;
        if(run>=3)return (last=='C'?"CT":"T")+"  /  "+run+" CONSECUTIVE ROUND WINS";
        if(s.ct+s.t>=8&&Math.abs(s.ct-s.t)<=1)return "CLOSE MATCH";
        return "";
    }
    BroadcastFrame frame(ArenaState s,long now){
        if(s.scene.equals("idle"))return new BroadcastFrame(session,"","",new BroadcastFrame.Card[0],null,0);
        boolean stale=s.scene.equals("stale_score");
        BroadcastFrame.Card[] cards=new BroadcastFrame.Card[slots()];
        for(int i=0;i<cards.length;i++){
            Loadout loadout=verified(s)&&i<s.cards.length?s.cards[i].loadout:null;
            cards[i]=new BroadcastFrame.Card(config.names[i],ledger[i].round(),ledger[i].stats(),loadout);
        }
        int known=0;for(int i=0;i<s.timeline.length();i++)if(s.timeline.charAt(i)!='?')known++;
        return new BroadcastFrame(session,phase,stale?"SCORE FEED PAUSED":context(s,phase),cards,
            !stale&&featured!=null&&featured.active(now)?featured:null,known);
    }
    String report(){
        return "Production sessions: "+joins+" | data gaps: "+gaps+" | conflicting MVP candidates: "+conflicts+
            "\nVerified production event counts: "+counts+"\n";
    }
}
