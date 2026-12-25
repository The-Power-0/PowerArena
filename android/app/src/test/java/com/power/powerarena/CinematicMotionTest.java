package com.power.powerarena;
import org.junit.Test;
import static org.junit.Assert.*;
public class CinematicMotionTest {
    @Test public void easedEntryAndPulseAreBounded(){
        assertEquals(0f,CinematicMotion.enter(-1,.5f),0f);
        assertEquals(1f,CinematicMotion.enter(2,.5f),0f);
        assertEquals(0f,CinematicMotion.pulse(0,2.8f),0f);
        assertEquals(1f,CinematicMotion.pulse(.22f,2.8f),.0001f);
        assertEquals(0f,CinematicMotion.pulse(3,2.8f),0f);
        for(int i=0;i<300;i++){
            float v=CinematicMotion.pulse(i/100f,2.8f);
            assertTrue(v>=0&&v<=1);
        }
    }
    @Test public void continuousMotionAndPerformanceCaps(){
        assertEquals(CinematicMotion.wave(16.999f,17,0),CinematicMotion.wave(17.001f,17,0),.001f);
        assertEquals(.5f,CinematicMotion.cycle(21,14),.0001f);
        assertTrue(CinematicMotion.particles(2,true,1)<=12);
        assertTrue(CinematicMotion.particles(2,false,1)<=76);
        assertTrue(CinematicMotion.particles(1,false,1)<CinematicMotion.particles(2,false,1));
    }
    @Test public void reserveLargestCelebrations(){
        float normal=CinematicMotion.energy("round_win","",false);
        assertTrue(normal<CinematicMotion.energy("round_win","COMEBACK COMPLETE",false));
        assertTrue(normal<CinematicMotion.energy("round_win","",true));
        assertTrue(CinematicMotion.energy("match_win","",false)>CinematicMotion.energy("round_win","COMEBACK COMPLETE",false));
        assertTrue(CinematicMotion.energy("idle","",false)<normal);
    }
}
