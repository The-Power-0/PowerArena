package com.power.powerarena;
import org.junit.Test;
import static org.junit.Assert.*;
public class RenderGovernorTest {
    @Test public void adaptiveHysteresisAndFixedModes(){
        RenderGovernor g=new RenderGovernor();assertEquals(30,g.target());
        for(int i=0;i<150;i++)g.sample(2,33);assertEquals(60,g.target());
        for(int i=0;i<12;i++)g.sample(18,28);assertEquals(30,g.target());
        for(int i=0;i<12;i++)g.sample(28,50);assertEquals(20,g.target());
        g.configure("60");for(int i=0;i<100;i++)g.sample(50,80);assertEquals(60,g.target());
        g.configure("Auto");assertEquals(30,g.target());
    }
}
