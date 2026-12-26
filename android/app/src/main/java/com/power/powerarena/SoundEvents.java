package com.power.powerarena;

import java.util.HashSet;
import java.util.Set;

/** Once-per-round event keys; only verified state from DirectEngine is consumed. */
final class SoundEvents {
    private final Set<String> played=new HashSet<>();
    private ArenaState previous;
    String next(ArenaState s,int mvpSlot){
        ArenaState old=previous;previous=s;
        if(s.scene.equals("idle")||s.scene.equals("warmup")){played.clear();return null;}
        if(old==null||!old.map.equals(s.map)||!old.game.equals(s.game)||s.ct+s.t<old.ct+old.t||
            old.scene.startsWith("match_")&&!s.scene.startsWith("match_")&&!ArenaState.scoreOnly(s.scene)){
            played.clear();return null;
        }
        if(ArenaState.scoreOnly(s.scene)||old.scene.equals("idle")||old.scene.equals("warmup"))return null;
        String event=null, key=null;
        if(s.scene.startsWith("match_")){event=s.scene;key="match";}
        else if(mvpSlot>=0){event=mvpSlot==0?"mvp_primary":"mvp_secondary";key="mvp:"+(s.ct+s.t);}
        else if(s.scene.equals("round_win")||s.scene.equals("round_loss")){
            boolean ct=s.scene.equals("round_win")==s.team.equals("CT");event=ct?"ct_win":"t_win";key="result:"+(s.ct+s.t);
        }else if(s.scene.startsWith("bomb_")){
            event=s.scene;key=event+":"+s.round;
        }else if(s.scene.equals("freeze")&&!old.scene.equals("freeze")){
            event="round_start";key=event+":"+s.round;
        }
        if(event==null||!played.add(key))return null;
        return event;
    }
    static int priority(String s){
        if(s.startsWith("match_"))return 100;
        if(s.startsWith("mvp_"))return 90;
        if(s.equals("ct_win")||s.equals("t_win"))return 60;
        if(s.startsWith("bomb_"))return 40;
        return 20;
    }
}
