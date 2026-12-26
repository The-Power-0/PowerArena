package com.power.powerarena;

/** Deterministic presentation vocabulary. Distinguishes public results from personal
 * victories, uses only verified stage labels, and preserves a neutral scoreboard during gaps.
 */
final class BroadcastPresentation {
    private BroadcastPresentation(){}
    static String title(ArenaState s,BroadcastFrame.Cue cue){
        if(cue!=null)return cue.type.equals("map_intro")?mapName(s.map):cue.title;
        if(s.broadcast!=null){
            if(s.scene.equals("stale_score"))return "LAST KNOWN SCORE";
            if(s.broadcast.phase.equals("gameover")&&ArenaState.scoreOnly(s.scene))return MatchDirector.publicFinal(s);
            if(s.broadcast.phase.equals("intermission"))return "INTERMISSION";
            if(s.broadcast.phase.equals("warmup"))return "WARMUP";
        }
        switch(s.scene){
            case "idle":return "AWAITING MATCH";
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
            case "intermission":return "INTERMISSION";
            case "match_win":return "VICTORY";
            case "match_loss":return "MATCH COMPLETE";
            case "match_draw":return "DRAW";
            default:return "POWERARENA";
        }
    }
    static String detail(ArenaState s,BroadcastFrame.Cue cue){
        if(cue!=null)return cue.detail;
        if(s.scene.equals("spectator"))return s.broadcast!=null&&s.broadcast.phase.equals("gameover")?"FINAL RESULT  /  PUBLIC SCORE":"PUBLIC SCOREBOARD  /  PLAYER VIEW UNAVAILABLE";
        if(s.scene.equals("stale_score"))return "TELEMETRY PAUSED";
        if(s.broadcast!=null&&!s.broadcast.context.isEmpty())return s.broadcast.context;
        switch(s.scene){
            case "warmup":return "PRE-MATCH";
            case "freeze":return "BUY PHASE";
            case "live":return "MATCH IN PROGRESS";
            case "bomb_planted":return "PUBLIC OBJECTIVE ANNOUNCEMENT";
            case "bomb_defused":case "bomb_exploded":return "ROUND OBJECTIVE COMPLETE";
            case "round_win":case "round_loss":case "round_over":return "ROUND RESULT";
            case "match_win":case "match_loss":case "match_draw":return "FINAL RESULT";
            case "intermission":return "SIDE SWITCH / BREAK";
            default:return "";
        }
    }
    static String mapName(String map){return map.replaceFirst("^de_","").replace('_',' ').toUpperCase(java.util.Locale.ROOT);}
    static String roundLabel(ArenaState s){
        if(s.broadcast!=null&&s.broadcast.phase.equals("gameover")||s.scene.startsWith("match_"))return "FINAL";
        if(ArenaState.scoreOnly(s.scene))return "PLAYED";
        if(s.scene.equals("intermission"))return "PLAYED";
        return "ROUND";
    }
    static int roundNumber(ArenaState s){
        int total=s.ct+s.t;
        if(!roundLabel(s).equals("ROUND"))return total;
        return Math.max(1,total+(s.scene.startsWith("round_")||s.scene.equals("bomb_defused")||s.scene.equals("bomb_exploded")?0:1));
    }
}
