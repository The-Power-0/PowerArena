package com.power.powerarena;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;

public class MatchDirectorTest {
    private final DirectConfig cfg=new DirectConfig(new String[]{"Jason","Sadie"},
        new String[]{"76561198000000001","76561198000000002"},new String[]{"a".repeat(64),"b".repeat(64)},true);
    private ArenaState state(String scene,int ct,int t,String team,String history){
        return new ArenaState(scene,1,"de_mirage","competitive",team,ct,t,ct+t,"",new ArenaState.Card[0],history);
    }
    private int[][] samples(int[] a,int[] b){return new int[][]{a,b};}
    private void feed(MatchDirector d,ArenaState s,String phase,int[][] samples,long now){
        d.accept(s,phase,"",samples,now,true);
    }
    private boolean has(BroadcastFrame.Cue[] cues,String type){return Arrays.stream(cues).anyMatch(c->c.type.equals(type));}
    @Test public void bootstrapDoesNotReplayHistoryAndPublicResultWorksWhenWatching(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("spectator",4,3,"","CTCTCTC"),"live",null,100);
        assertEquals(0,d.drain().length);
        feed(d,state("spectator",5,3,"","CTCTCTCC"),"live",null,200);
        BroadcastFrame.Cue[] events=d.drain();
        assertEquals(1,events.length);assertEquals("round_result",events[0].type);assertEquals("ct_win",events[0].sound);
        feed(d,state("spectator",5,3,"","CTCTCTCC"),"live",null,300);
        assertEquals(0,d.drain().length);
    }
    @Test public void delayedHistoryFillsOnlyRecentResultAndNeverHistoricalReplay(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("spectator",0,0,"",""),"live",null,100);
        feed(d,state("spectator",1,0,"","?"),"live",null,200);
        assertEquals(0,d.drain().length);
        feed(d,state("spectator",1,0,"","C"),"live",null,400);
        assertTrue(has(d.drain(),"round_result"));
        feed(d,state("spectator",3,0,"","CCC"),"live",null,500);
        assertEquals(0,d.drain().length);
    }
    @Test public void lateMvpSameBoundaryKeepsBaselineAndDeduplicates(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("freeze",0,0,"CT",""),"live",samples(new int[]{0,0,0,0},new int[]{0,0,0,0}),100);
        feed(d,state("round_win",1,0,"CT","C"),"live",samples(new int[]{3,0,0,0},new int[]{2,0,0,0}),500);
        assertTrue(has(d.drain(),"round_result"));
        // Second packet with same score carries the now-updated MVP counter.
        feed(d,state("freeze",1,0,"CT","C"),"live",samples(new int[]{-1,-1,-1,1},null),800);
        BroadcastFrame.Cue[] cues=d.drain();assertEquals(1,cues.length);assertEquals("mvp_primary",cues[0].sound);
        assertArrayEquals(new int[]{3,0,0,1},d.frame(state("freeze",1,0,"CT","C"),800).cards[0].stats);
        feed(d,state("freeze",1,0,"CT","C"),"live",samples(new int[]{3,0,0,1},null),900);
        assertEquals(0,d.drain().length);
    }
    @Test public void retainedStatsAreBoundaryLabeledAndNoWatchedDataOrLoadout(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("round_win",3,1,"CT","CCCT"),"live",samples(new int[]{8,3,1,1},new int[]{7,2,3,0}),100);
        ArenaState watcher=state("spectator",3,2,"","CCCTT");
        feed(d,watcher,"live",null,200);
        BroadcastFrame model=d.frame(watcher,200);
        assertEquals(4,model.cards[0].round);
        assertArrayEquals(new int[]{8,3,1,1},model.cards[0].stats);
        assertNull(model.cards[0].loadout);assertEquals(4,model.cards[1].round);
        assertEquals(5,model.observedRounds);
    }
    @Test public void reconnectDoesNotCelebrateMissedRoundOrMvp(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("freeze",0,0,"CT",""),"live",samples(new int[]{0,0,0,0},null),100);d.drain();
        feed(d,state("round_win",1,0,"CT","C"),"live",samples(new int[]{5,0,0,1},null),16001);
        assertEquals(0,d.drain().length);
    }
    @Test public void finalHasHighestPriorityAndNeutralIfNoOwnPerspective(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("spectator",12,7,"",""),"live",null,100);
        ArenaState s=state("spectator",13,7,"","???????????????????C");
        feed(d,s,"gameover",null,200);BroadcastFrame.Cue[] cues=d.drain();
        assertTrue(has(cues,"match_final"));assertEquals("CT MATCH VICTORY",d.frame(s,200).cue.title);
        assertEquals("",d.frame(s,200).cue.sound);
        assertEquals("FINAL",BroadcastPresentation.roundLabel(s.withBroadcast(d.frame(s,200))));
    }
    @Test public void simultaneousConflictingMvpIsSuppressed(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("freeze",0,0,"CT",""),"live",samples(new int[]{0,0,0,0},new int[]{0,0,0,0}),100);
        feed(d,state("round_win",1,0,"CT","C"),"live",samples(new int[]{2,0,0,1},new int[]{3,0,0,1}),200);
        assertFalse(has(d.drain(),"mvp"));assertTrue(d.report().contains("conflicting MVP candidates: 1"));
    }
    @Test public void noAceOrClutchGuessFromIncompleteSamples(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("freeze",0,0,"CT",""),"live",samples(new int[]{0,0,0,0},null),100);
        feed(d,state("round_win",1,0,"CT","C"),"live",samples(new int[]{5,0,0,0},null),200);
        BroadcastFrame.Cue[] cues=d.drain();
        assertTrue(has(cues,"milestone"));
        for(BroadcastFrame.Cue c:cues){assertFalse(c.title.contains("ACE"));assertFalse(c.detail.contains("CLUTCH"));}
        assertTrue(d.frame(state("round_win",1,0,"CT","C"),200).cue.detail.contains("5 VERIFIED KILLS"));
    }
    @Test public void mapIntroAndRoundStartAndCueExpiration(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("warmup",0,0,"CT",""),"warmup",null,100);
        assertTrue(has(d.drain(),"map_intro"));
        feed(d,state("freeze",0,0,"CT",""),"live",null,200);
        feed(d,state("live",0,0,"CT",""),"live",null,300);
        assertTrue(has(d.drain(),"round_start"));
        assertNull(d.frame(state("live",0,0,"CT",""),3000).cue);
    }
    @Test public void completedLedgerRejectsCounterRegressionsAndGaps(){
        CompletedLedger l=new CompletedLedger();
        l.capture(2,new int[]{9,3,2,0});l.capture(3,new int[]{10,3,-1,0});
        l.capture(3,new int[]{8,2,3,1});
        assertArrayEquals(new int[]{10,3,3,1},l.stats());assertEquals(1,l.delta(3));
        l.capture(5,new int[]{14,4,3,2});assertEquals(-1,l.delta(3));
    }
    @Test public void neutralFinalUpgradesExactlyOnceWhenOwnIdentityReturns(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("spectator",12,7,"",""),"live",null,100);
        feed(d,state("spectator",13,7,"",""),"gameover",null,200);
        assertTrue(has(d.drain(),"match_final"));
        feed(d,state("match_win",13,7,"CT",""),"gameover",null,400);
        BroadcastFrame.Cue[] cues=d.drain();assertEquals(1,cues.length);
        assertEquals("match_win",cues[0].sound);
        feed(d,state("match_win",13,7,"CT",""),"gameover",null,500);
        assertEquals(0,d.drain().length);
    }
    @Test public void ownFreezeToLiveAcrossMissingPlayerViewIsStillVerified(){
        MatchDirector d=new MatchDirector(cfg);
        feed(d,state("freeze",2,1,"CT","CCT"),"live",null,100);
        feed(d,state("spectator",2,1,"","CCT"),"live",null,200);
        feed(d,state("live",2,1,"CT","CCT"),"live",null,300);
        assertTrue(has(d.drain(),"round_start"));
    }
}
