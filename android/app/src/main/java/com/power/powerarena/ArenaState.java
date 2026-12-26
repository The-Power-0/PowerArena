package com.power.powerarena;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class ArenaState {
    static final Set<String> SCENES = new HashSet<>(Arrays.asList(
            "idle","warmup","freeze","live","round_win","round_loss","round_over",
            "intermission","match_win","match_loss","match_draw","bomb_planted","bomb_defused","bomb_exploded","spectator","stale_score"));
    final String scene, map, game, team, mvp;
    final long id;
    final int ct, t, round;
    final Card[] cards;
    final String timeline;
    final BroadcastFrame broadcast;
    ArenaState(String scene, long id, String map, String game, String team, int ct,
               int t, int round, String mvp, Card[] cards) {
        this(scene,id,map,game,team,ct,t,round,mvp,cards,"");
    }
    ArenaState(String scene,long id,String map,String game,String team,int ct,int t,int round,String mvp,Card[] cards,String timeline){
        this(scene,id,map,game,team,ct,t,round,mvp,cards,timeline,null);
    }
    private ArenaState(String scene,long id,String map,String game,String team,int ct,int t,int round,String mvp,Card[] cards,String timeline,BroadcastFrame broadcast){
        this.broadcast=broadcast;
        this.timeline=timeline;
        this.scene=scene; this.id=id; this.map=map; this.game=game; this.team=team;
        this.ct=ct; this.t=t; this.round=round; this.mvp=mvp; this.cards=cards;
    }
    ArenaState withBroadcast(BroadcastFrame frame){return new ArenaState(scene,id,map,game,team,ct,t,round,mvp,cards,timeline,frame);}
    static final class Card {
        final String name; final int[] stats; final Loadout loadout;
        Card(String name,int[] stats) { this(name,stats,null); }
        Card(String name,int[] stats,Loadout loadout){this.name=name;this.stats=stats;this.loadout=loadout;}
    }
    boolean samePresentation(ArenaState b){
        if(b==null||id!=b.id||ct!=b.ct||t!=b.t||round!=b.round||!scene.equals(b.scene)||!map.equals(b.map)||
            !game.equals(b.game)||!team.equals(b.team)||!mvp.equals(b.mvp)||!timeline.equals(b.timeline)||cards.length!=b.cards.length||(broadcast==null?b.broadcast!=null:!broadcast.same(b.broadcast)))return false;
        for(int i=0;i<cards.length;i++){
            Card a=cards[i],c=b.cards[i];
            if(!a.name.equals(c.name)||!Arrays.equals(a.stats,c.stats)||(a.loadout==null?c.loadout!=null:!a.loadout.same(c.loadout)))return false;
        }
        return true;
    }
    static boolean scoreOnly(String scene){return scene.equals("spectator")||scene.equals("stale_score");}
    static ArenaState idle() { return new ArenaState("idle",0,"","","",0,0,0,"",new Card[0]); }
    static int value(JSONObject o,String k,int max) {
        Object v=o.opt(k);
        if (!(v instanceof Integer || v instanceof Long)) throw new IllegalArgumentException("Invalid state");
        long n=((Number)v).longValue();
        if(n<0 || n>max) throw new IllegalArgumentException("Invalid state");
        return (int)n;
    }
    static String label(JSONObject o,String k,int max) {
        String s=o.optString(k,"");
        if(o.isNull(k)) return "";
        s=s.replaceAll("[\\p{Cntrl}\\p{Cf}]", "");
        return s.substring(0, Math.min(s.length(),max));
    }
    static ArenaState parse(String json) throws Exception {
        JSONObject o=new JSONObject(json);
        if(!"competitive_conservative".equals(o.optString("mode"))) throw new IllegalArgumentException("Unsupported state mode");
        String scene=o.optString("scene");
        if(!SCENES.contains(scene)) throw new IllegalArgumentException("Unknown scene");
        if(scene.equals("idle")) return idle();
        JSONObject score=o.getJSONObject("score");
        if(scoreOnly(scene))return new ArenaState(scene,o.getLong("scene_id"),label(o,"map",48),label(o,"game_mode",24),"",value(score,"CT",250),value(score,"T",250),value(o,"round",250),"",new Card[0]);
        String team=o.optString("team");
        if(!team.equals("CT") && !team.equals("T")) throw new IllegalArgumentException("Invalid side");
        JSONArray players=o.optJSONArray("players");
        Card[] cards=new Card[Math.min(players==null?0:players.length(),2)];
        for(int i=0;i<cards.length;i++){
            JSONObject p=players.getJSONObject(i);
            JSONObject stats=p.optJSONObject("stats");
            cards[i]=new Card(label(p,"name",24),stats==null?null:new int[]{
                value(stats,"kills",9999),value(stats,"deaths",9999),value(stats,"assists",9999),value(stats,"mvps",9999)});
        }
        String mvp=(scene.startsWith("round_")||scene.startsWith("match_")||scene.equals("intermission"))?label(o,"mvp",24):"";
        return new ArenaState(scene,o.getLong("scene_id"),label(o,"map",48),label(o,"game_mode",24),
                team,value(score,"CT",250),value(score,"T",250),value(o,"round",250),mvp,cards);
    }
    static final String[] DEMO_SCENES={"idle","warmup","freeze","live","bomb_planted","bomb_defused","bomb_exploded","round_win","round_loss","round_win","intermission","match_win","match_loss","match_draw","spectator"};
    static ArenaState demo(int index){
        String[] scenes=DEMO_SCENES;
        int i=((index%scenes.length)+scenes.length)%scenes.length;
        if(i==0)return idle();
        if(scenes[i].equals("spectator"))return new ArenaState("spectator",i,"de_mirage","competitive","",8,7,16,"",new Card[0]);
        return new ArenaState(scenes[i],i,"de_mirage","competitive",i>=10?"T":"CT",i==11?9:i>=12?13:9,i==11||i==13?13:7,16,
                i==9?"Player Two":"",new Card[]{new Card("Player One",new int[]{18,10,4,2},Loadout.of("weapon_m4a1","weapon_usp_silencer")),new Card("Player Two",new int[]{15,11,6,3},Loadout.of("weapon_awp","weapon_deagle"))},"CCTTCTCCCTCTCCTT");
    }
}

