package com.power.powerarena;

import org.json.JSONObject;
import org.json.JSONArray;

/** Explicitly armed, isolated synthetic scene state. No real GSI data is retained here. */
final class TestScene {
    private long serial;
    private final MatchTimeline timeline=new MatchTimeline();
    private ArenaState state=ArenaState.idle();
    synchronized ArenaState snapshot(){return state;}
    synchronized boolean accept(JSONObject o,DirectConfig cfg){
        try{
            String scene=o.getString("scene"),team=o.getString("team"),map=o.getString("map");
            if(!ArenaState.SCENES.contains(scene)||!(team.equals("CT")||team.equals("T"))||!map.matches("[a-zA-Z0-9_]{1,48}"))return false;
            int ct=ArenaState.value(o,"ct",250),t=ArenaState.value(o,"t",250),round=ArenaState.value(o,"round",250);
            int mvp=ArenaState.value(o,"mvp",2);
            JSONArray stats=o.getJSONArray("stats");
            if(stats.length()!=2)return false;
            ArenaState.Card[] cards=new ArenaState.Card[2];
            JSONArray kits=o.optJSONArray("loadouts");
            for(int i=0;i<2;i++){
                JSONArray a=stats.getJSONArray(i);
                if(a.length()!=4)return false;
                int[] v=new int[4];
                for(int j=0;j<4;j++){
                    Object n=a.get(j);if(!(n instanceof Integer||n instanceof Long))return false;
                    long value=((Number)n).longValue();if(value<0||value>9999)return false;v[j]=(int)value;
                }
                Loadout kit=null;
                if(kits!=null&&(scene.equals("freeze")||scene.equals("live"))){
                    JSONArray k=kits.optJSONArray(i);
                    if(k!=null&&k.length()==2)kit=Loadout.of(k.optString(0),k.optString(1));
                }
                cards[i]=new ArenaState.Card(cfg.names[i],v,kit);
            }
            boolean finished=scene.startsWith("round_")||scene.startsWith("match_")||scene.equals("intermission")||
                scene.equals("bomb_defused")||scene.equals("bomb_exploded");
            if(scene.equals("idle")||scene.equals("warmup"))timeline.clear();
            else timeline.update(map,"competitive",scene.startsWith("match_")?"gameover":scene.equals("intermission")?"intermission":"live",team,ct,t,"",null);
            state=ArenaState.scoreOnly(scene)?new ArenaState(scene,++serial,map,"competitive","",ct,t,round,"",new ArenaState.Card[0],timeline.history()):
                new ArenaState(scene,++serial,map,"competitive",team,ct,t,round,finished&&mvp>0?cfg.names[mvp-1]:"",cards,timeline.history());
            return true;
        }catch(Exception e){return false;}
    }
}
