package com.power.powerarena;

import java.util.Arrays;
import org.json.JSONObject;

/** Per-match public round history. Unknown rounds are explicit; never reconstruct from totals. */
final class MatchTimeline {
    private final char[] rounds=new char[500];
    private final String[] reasons=new String[500];
    private String map="",mode="",phase="",side="";
    private int ct,t,total;
    MatchTimeline(){clear();}
    void clear(){Arrays.fill(rounds,'?');Arrays.fill(reasons,"");map=mode=phase=side="";ct=t=total=0;}
    void update(String nextMap,String nextMode,String nextPhase,String nextSide,int nextCt,int nextT,
                String publicWinner,JSONObject history){
        int nextTotal=nextCt+nextT;
        if(nextTotal<0||nextTotal>rounds.length)return;
        if(nextPhase.equals("warmup")){clear();return;}
        boolean same=map.equals(nextMap)&&mode.equals(nextMode)&&nextTotal>=total&&
            !(phase.equals("gameover")&&!nextPhase.equals("gameover"));
        if(!same)clear();
        if(same&&nextTotal==total+1){
            char result='?';
            if(publicWinner.equals("CT"))result='C';
            else if(publicWinner.equals("T"))result='T';
            else if(!side.isEmpty()&&side.equals(nextSide)&&!phase.equals("intermission")){
                if(nextCt==ct+1&&nextT==t)result='C';
                if(nextT==t+1&&nextCt==ct)result='T';
            }
            if(result!='?')rounds[nextTotal-1]=result;
        }
        // Server-provided public history can fill gaps, including mid-match startup.
        if(history!=null)for(int i=1;i<=nextTotal;i++){
            Object v=history.opt(Integer.toString(i));
            if(!(v instanceof String))continue;
            String s=(String)v;
            if(s.matches("ct_win_[a-z_]{1,32}"))rounds[i-1]='C';
            else if(s.matches("t_win_[a-z_]{1,32}"))rounds[i-1]='T';
            else continue;
            switch(s){
                case "ct_win_defuse":reasons[i-1]="DEFUSE";break;
                case "t_win_bomb":reasons[i-1]="BOMB EXPLOSION";break;
                case "ct_win_time":reasons[i-1]="TIME EXPIRED";break;
                case "ct_win_elimination":case "t_win_elimination":reasons[i-1]="ELIMINATION";break;
                default:reasons[i-1]="";
            }
        }
        map=nextMap;mode=nextMode;phase=nextPhase;side=nextSide;ct=nextCt;t=nextT;total=nextTotal;
    }
    String reason(int round){return round>0&&round<=total?reasons[round-1]:"";}
    String history(){return new String(rounds,0,total);}
}

