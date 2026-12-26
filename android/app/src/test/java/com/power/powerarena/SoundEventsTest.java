package com.power.powerarena;
import org.junit.Test;
import static org.junit.Assert.*;
public class SoundEventsTest {
    private ArenaState s(String scene,int score,int round){return new ArenaState(scene,1,"de_example","competitive","CT",score,0,round,"",new ArenaState.Card[0]);}
    @Test public void deduplicatesAndAllowsLateMvp(){
        SoundEvents e=new SoundEvents();
        assertNull(e.next(s("live",0,1),-1));
        assertEquals("bomb_planted",e.next(s("bomb_planted",0,1),-1));
        assertNull(e.next(s("bomb_planted",0,1),-1));
        assertEquals("ct_win",e.next(s("round_win",1,1),-1));
        assertEquals("mvp_secondary",e.next(s("round_win",1,1),1));
        assertNull(e.next(s("round_win",1,1),1));
        assertEquals("round_start",e.next(s("freeze",1,2),-1));
        assertNull(e.next(s("freeze",1,2),-1));
    }
    @Test public void ignoresInitialAndUnverifiedStates(){
        SoundEvents e=new SoundEvents();assertNull(e.next(s("round_win",4,4),-1));
        assertNull(e.next(s("spectator",4,4),-1));assertNull(e.next(s("stale_score",4,4),-1));
        assertTrue(SoundEvents.priority("mvp_primary")>SoundEvents.priority("ct_win"));
    }
}
