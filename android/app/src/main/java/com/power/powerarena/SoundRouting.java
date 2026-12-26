package com.power.powerarena;

/** Audio is selected only from trusted semantic cues, never raw opponent or spectator state. */
final class SoundRouting {
    static String route(BroadcastFrame.Cue cue,ArenaState s,SoundLibrary lib){
        String key=cue.sound;
        if(cue.type.equals("round_start")){
            if(!ArenaState.scoreOnly(s.scene)&&("CT".equals(s.team)||"T".equals(s.team))){
                String team="round_start/"+("CT".equals(s.team)?"ct":"t");
                if(lib.present(team))return team;
            }
            key="round_start";
        }else if(cue.type.equals("match_final")){
            if(!lib.present(key)){
                if(cue.detail.equals("FINAL RESULT / VERIFIED SIDE"))return "";
                key="match_final";
            }
        }else if(cue.type.equals("round_result")&&!lib.present(key)&&!ArenaState.scoreOnly(s.scene)&&!s.team.isEmpty()){
            key=(s.team.equals("CT")==cue.sound.equals("ct_win"))?"round_result_win":"round_result_loss";
        }
        return lib.present(key)?key:"";
    }
    static int priority(String key){
        if(key.isEmpty())return -1;
        if(key.startsWith("match_"))return 100;
        if(key.startsWith("mvp_"))return 90;
        if(key.startsWith("side_switch")||key.equals("intermission"))return 80;
        if(key.equals("player_milestone"))return 70;
        if(key.equals("bomb_defused")||key.equals("bomb_exploded"))return 65;
        if(key.equals("ct_win")||key.equals("t_win")||key.startsWith("round_result")||key.equals("round_draw"))return 60;
        if(key.equals("last_round_half"))return 50;
        if(key.startsWith("bomb_"))return 42;
        if(key.equals("map_intro"))return 35;
        return 25;
    }
}
