package com.power.powerarena;

/** Presentation-only observations from projected score and completed-round cards.
 * Gaps, side changes and resets discard streaks rather than inventing history. */
final class HypeTracker {
    private String map="",game="",team="",mode="",event="",lastMvp="";
    private int rounds=-1,own,other,streak,deficit,mvpStreak;
    private final int[] lastKills={-1,-1};
    private long lastId=-1;
    private int lastResult=-1,mvpRound=-1;
    void reset(){map=game=team=mode=event=lastMvp="";rounds=-1;own=other=streak=deficit=mvpStreak=0;
        lastKills[0]=lastKills[1]=-1;lastId=-1;lastResult=-1;mvpRound=-1;}
    private static boolean completed(ArenaState s){return s.scene.startsWith("round_")||s.scene.startsWith("match_")||
        s.scene.equals("bomb_defused")||s.scene.equals("bomb_exploded");}
    String update(ArenaState s,String source){
        if(s.scene.equals("idle")||s.scene.equals("warmup")||s.scene.equals("spectator")||s.team.isEmpty()){reset();return "";}
        int total=s.ct+s.t,us=s.team.equals("CT")?s.ct:s.t,them=s.team.equals("CT")?s.t:s.ct;
        if(!map.equals(s.map)||!game.equals(s.game)||!team.equals(s.team)||!mode.equals(source)||
            total<rounds||us<own||them<other||total>rounds+1){reset();}
        boolean first=rounds<0;
        if(s.id!=lastId){event="";lastId=s.id;}
        map=s.map;game=s.game;team=s.team;mode=source;
        if(first){rounds=total;own=us;other=them;deficit=Math.max(0,them-us);}
        // A score advance may arrive before the completed-round packet; capture only at result.
        if(completed(s)&&total!=lastResult){
            if(!first&&total==rounds+1){
                if(us==own+1&&them==other){streak=Math.max(0,streak)+1;
                    if(streak>=3)event=streak+" ROUND WIN STREAK";
                    if(deficit>=3&&us>=them){event="COMEBACK COMPLETE";deficit=0;}
                }else if(them==other+1&&us==own){streak=0;lastMvp="";mvpStreak=0;}
                else {streak=0;mvpStreak=0;lastMvp="";}
            }else if(total!=rounds){streak=0;lastMvp="";mvpStreak=0;}
            deficit=Math.max(deficit,them-us);rounds=total;own=us;other=them;lastResult=total;
            // If card appears late on the same scene, milestone detection below still works.
            if(mvpRound>=0&&total>mvpRound+1){lastMvp="";mvpStreak=0;}
        }
        if(completed(s)){
            if(!s.mvp.isEmpty()&&mvpRound!=total){
                mvpStreak=s.mvp.equals(lastMvp)&&mvpRound==total-1?mvpStreak+1:1;
                lastMvp=s.mvp;mvpRound=total;
                if(mvpStreak>=2)event=s.mvp+"  •  "+mvpStreak+" MVP STREAK";
            }
            for(int i=0;i<Math.min(2,s.cards.length);i++){
                ArenaState.Card c=s.cards[i];if(c.stats==null)continue;
                int kills=c.stats[0];
                if(lastKills[i]>=0&&kills>lastKills[i]&&kills/10>lastKills[i]/10)event=c.name+"  •  "+(kills/10*10)+" KILLS";
                lastKills[i]=kills;
            }
            // Result labels are all based on the public final score.
            if(s.scene.equals("match_win")&&us-them>=8)event="DOMINANT VICTORY";
        }
        if(!event.isEmpty())return event;
        if((s.game.equals("competitive")||s.game.equals("premier"))&&!s.scene.startsWith("match_")){
            if(us>=12&&them>=12)return "OVERTIME SCORE";
            if(us==12&&them<12)return "MATCH POINT";
            if(them==12&&us<12)return "OPPONENT MATCH POINT";
        }
        if(total>=8&&Math.abs(us-them)<=1)return "CLOSE MATCH";
        return "";
    }
}
