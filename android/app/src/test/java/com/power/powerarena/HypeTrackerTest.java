package com.power.powerarena;
import org.junit.Test;
import static org.junit.Assert.*;
public class HypeTrackerTest {
    private ArenaState state(String scene,int ct,int t,long id,String side,String mvp,int kills){
        return new ArenaState(scene,id,"de_mirage","competitive",side,ct,t,ct+t,mvp,
            new ArenaState.Card[]{new ArenaState.Card("Player",new int[]{kills,0,0,0})});
    }
    @Test public void consecutiveObservedRoundsAndDedup(){
        HypeTracker h=new HypeTracker();
        h.update(state("round_over",0,0,1,"CT","",0),"LIVE");
        h.update(state("round_win",1,0,2,"CT","",1),"LIVE");
        h.update(state("round_win",2,0,3,"CT","",2),"LIVE");
        ArenaState three=state("round_win",3,0,4,"CT","",3);
        assertEquals("3 ROUND WIN STREAK",h.update(three,"LIVE"));
        assertEquals("3 ROUND WIN STREAK",h.update(three,"LIVE"));
        assertEquals("",h.update(state("round_win",5,0,5,"CT","",5),"LIVE"));
        assertEquals("",h.update(state("round_win",6,0,6,"T","",6),"LIVE"));
    }
    @Test public void publicScoreLabelsAndMilestone(){
        HypeTracker h=new HypeTracker();
        assertEquals("MATCH POINT",h.update(state("live",12,8,1,"CT","",9),"LIVE"));
        h.reset();assertEquals("OVERTIME SCORE",h.update(state("live",12,12,2,"CT","",9),"LIVE"));
        h.reset();h.update(state("round_win",4,0,3,"CT","",9),"LIVE");
        assertEquals("Player  •  10 KILLS",h.update(state("round_win",5,0,4,"CT","",10),"LIVE"));
        assertEquals("",h.update(ArenaState.idle(),"LIVE"));
        assertEquals("",h.update(state("round_win",6,0,5,"CT","",20),"LIVE"));
    }
}
