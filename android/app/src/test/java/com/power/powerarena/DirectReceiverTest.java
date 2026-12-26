package com.power.powerarena;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class DirectReceiverTest {
    private final DirectConfig cfg=new DirectConfig(new String[]{"Jason","Sadie"},
        new String[]{"76561198000000001","76561198000000002"},
        new String[]{"a".repeat(64),"b".repeat(64)},true);
    private long now=100;
    private JSONObject packet(int slot,String phase,int ct,int t,int mvp) throws Exception {
        return new JSONObject().put("auth",new JSONObject().put("token",cfg.tokens[slot]))
            .put("provider",new JSONObject().put("appid",730).put("steamid",cfg.ids[slot]).put("timestamp",1000+ct+t))
            .put("map",new JSONObject().put("name","de_mirage").put("mode","competitive").put("phase","live").put("round",ct+t)
                .put("team_ct",new JSONObject().put("score",ct)).put("team_t",new JSONObject().put("score",t)))
            .put("round",new JSONObject().put("phase",phase).put("win_team","CT"))
            .put("player",new JSONObject().put("steamid",cfg.ids[slot]).put("activity","playing").put("team","CT")
                .put("match_stats",new JSONObject().put("kills",9).put("deaths",2).put("assists",3).put("mvps",mvp).put("score",20))
                .put("state",new JSONObject().put("health",1)))
            .put("bomb",new JSONObject().put("state","planted"));
    }
    @Test public void primaryOwnsDisplayAndLiveStatsNeverExposed() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        assertTrue(e.ingest(1,packet(1,"live",5,4,0)));assertEquals("idle",e.snapshot().scene);
        assertTrue(e.ingest(0,packet(0,"live",2,1,0)));ArenaState s=e.snapshot();
        assertEquals("live",s.scene);assertEquals(2,s.ct);assertNull(s.cards[0].stats);assertNull(s.cards[1].stats);
    }
    @Test public void completedRoundAndMvpThenFreezeCards() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(1,packet(1,"over",1,0,0));e.ingest(0,packet(0,"over",1,0,0));
        ArenaState a=e.snapshot();assertEquals("round_win",a.scene);assertNotNull(a.cards[1].stats);assertEquals("",a.mvp);
        e.ingest(0,packet(0,"over",2,0,1));e.ingest(1,packet(1,"over",2,0,0));
        assertEquals("Jason",e.snapshot().mvp);
        e.ingest(0,packet(0,"live",2,0,5));assertEquals("",e.snapshot().mvp);
        assertEquals(1,e.snapshot().cards[0].stats[3]);
    }
    @Test public void buyPhaseRecoversBothCardsAfterDeathAndDoesNotReadLiveStats() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"live",3,2,0));e.ingest(1,packet(1,"live",3,2,0));
        JSONObject watched=watching(4,2,"over");e.ingest(0,watched);
        JSONObject second=packet(1,"over",4,2,99);second.getJSONObject("player").put("steamid",cfg.ids[0]);
        e.ingest(1,second);assertEquals(0,e.snapshot().cards.length);
        JSONObject freeze2=packet(1,"freezetime",4,2,2);
        freeze2.getJSONObject("player").getJSONObject("match_stats").remove("score");
        freeze2.getJSONObject("map").put("round",7);
        e.ingest(1,freeze2);
        JSONObject freeze1=packet(0,"freezetime",4,2,1);
        freeze1.getJSONObject("player").getJSONObject("match_stats").remove("score");
        freeze1.getJSONObject("player").remove("activity");
        e.ingest(0,freeze1);
        ArenaState s=e.snapshot();assertEquals("freeze",s.scene);
        assertEquals(1,s.cards[0].stats[3]);assertEquals(2,s.cards[1].stats[3]);assertEquals("",s.mvp);
        JSONObject live=packet(0,"live",4,2,10);live.getJSONObject("player").getJSONObject("match_stats").put("kills",999);
        e.ingest(0,live);s=e.snapshot();assertEquals(9,s.cards[0].stats[0]);assertEquals(1,s.cards[0].stats[3]);
    }
    @Test public void partialOwnCountersAreNotInventedOrReplacedWithWatchedStats() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        JSONObject p=packet(0,"freezetime",2,1,0);
        JSONObject stats=p.getJSONObject("player").getJSONObject("match_stats");stats.remove("score");stats.remove("mvps");stats.remove("assists");
        e.ingest(0,p);assertArrayEquals(new int[]{9,2,-1,-1},e.snapshot().cards[0].stats);
        JSONObject fake=packet(1,"freezetime",2,1,99);fake.getJSONObject("player").put("steamid",cfg.ids[0]);e.ingest(1,fake);
        assertNull(e.snapshot().cards[1].stats);
        JSONObject wrongSide=packet(1,"freezetime",2,1,5);wrongSide.getJSONObject("player").put("team","T");e.ingest(1,wrongSide);
        assertNull(e.snapshot().cards[1].stats);
        assertTrue(e.diagnosticReport().contains("ownMatchStatsFields=2/4"));
    }
    @Test public void loadoutIsOwnBuyPhaseOnlyAndClearedByResult(){
        DirectEngine e=new DirectEngine(cfg,()->now);
        try{
            JSONObject p=packet(0,"freezetime",2,1,0);
            JSONObject weapons=new JSONObject("{\"weapon_0\":{\"name\":\"weapon_ak47\",\"ammo_clip\":30},\"weapon_1\":{\"name\":\"weapon_glock\"},\"weapon_2\":{\"name\":\"weapon_flashbang\"}}");
            p.getJSONObject("player").put("weapons",weapons);e.ingest(0,p);
            assertEquals("AK-47",e.snapshot().cards[0].loadout.primary);
            assertEquals("Glock-18",e.snapshot().cards[0].loadout.secondary);
            JSONObject live=packet(0,"live",2,1,0);
            live.getJSONObject("player").put("weapons",new JSONObject("{\"weapon_0\":{\"name\":\"weapon_awp\"}}"));
            e.ingest(0,live);assertEquals("AK-47",e.snapshot().cards[0].loadout.primary);
            JSONObject other=packet(1,"freezetime",2,1,0);
            other.getJSONObject("player").put("steamid",cfg.ids[0]).put("weapons",weapons);
            e.ingest(1,other);assertNull(e.snapshot().cards[1].loadout);
            e.ingest(0,packet(0,"over",3,1,0));assertNull(e.snapshot().cards[0].loadout);
            assertEquals("???C",e.snapshot().timeline);
        }catch(Exception ex){throw new AssertionError(ex);}
    }
    @Test public void explicitMapHistoryWorksWithoutOwnIdentity() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        JSONObject p=watching(2,1,"live");
        p.getJSONObject("map").put("round_wins",new JSONObject("{\"1\":\"ct_win_defuse\",\"2\":\"t_win_elimination\",\"3\":\"ct_win_time\"}"));
        e.ingest(0,p);assertEquals("CTC",e.snapshot().timeline);
        assertEquals(0,e.snapshot().cards.length);
    }
    @Test public void credentialsSpectatorAndStaleFailClosed() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        JSONObject wrong=packet(0,"live",1,0,0);wrong.getJSONObject("auth").put("token","bad");
        assertFalse(e.ingest(0,wrong));assertEquals("idle",e.snapshot().scene);
        e.ingest(0,packet(0,"live",1,0,0));assertEquals("live",e.snapshot().scene);
        JSONObject spectating=packet(0,"live",1,0,0);spectating.getJSONObject("player").put("steamid",cfg.ids[1]);
        assertTrue(e.ingest(0,spectating));assertEquals("spectator",e.snapshot().scene);
        e.ingest(0,packet(0,"live",1,0,0));now+=15001;assertEquals("stale_score",e.snapshot().scene);
    }
    private JSONObject watching(int ct,int t,String phase) throws Exception {
        JSONObject p=packet(0,phase,ct,t,99);
        p.getJSONObject("player").put("steamid",cfg.ids[1]).put("team","T");
        p.getJSONObject("round").put("bomb","planted");
        return p;
    }
    @Test public void spectatorContinuesOnlyPublicScoreThenRecovers() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"over",8,7,1));
        e.ingest(1,packet(1,"over",8,7,1));
        assertNotNull(e.snapshot().cards[0].stats);
        JSONObject withoutRound=watching(8,7,"live");withoutRound.remove("round");e.ingest(0,withoutRound);
        ArenaState s=e.snapshot();
        assertEquals("spectator",s.scene);assertEquals("",s.team);assertEquals("",s.mvp);
        assertEquals(0,s.cards.length);assertEquals(8,s.ct);assertEquals(7,s.t);
        e.ingest(1,packet(1,"over",9,7,2));
        e.ingest(0,watching(9,7,"over"));s=e.snapshot();
        assertEquals("spectator",s.scene);assertEquals(9,s.ct);assertEquals(0,s.cards.length);
        e.ingest(0,packet(0,"freezetime",9,7,1));s=e.snapshot();
        assertEquals("freeze",s.scene);assertEquals("CT",s.team);assertNotNull(s.cards[0].stats);
        assertNotNull(s.cards[1].stats);assertEquals("",s.mvp);
    }
    @Test public void publicScoreWorksWithoutAnyPlayerOrRoundData() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        JSONObject dead=watching(8,7,"live");dead.remove("player");dead.remove("round");
        dead.getJSONObject("map").remove("round");
        assertTrue(e.ingest(0,dead));ArenaState s=e.snapshot();
        assertEquals("spectator",s.scene);assertEquals(8,s.ct);assertEquals(7,s.t);
        assertEquals("",s.team);assertEquals(0,s.cards.length);assertEquals("",s.mvp);
        JSONObject partial=watching(9,7,"over");partial.remove("player");partial.remove("round");
        partial.getJSONObject("map").remove("mode");partial.getJSONObject("map").remove("phase");
        assertTrue(e.ingest(0,partial));s=e.snapshot();
        assertEquals("spectator",s.scene);assertEquals(9,s.ct);
        assertEquals(0,s.cards.length);assertEquals("",s.mvp);
        e.ingest(0,packet(0,"freezetime",9,7,1));assertEquals("freeze",e.snapshot().scene);
    }
    @Test public void missingScoresHoldOnlySanitizedLastScoreThenExpire() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"over",8,7,0));assertNotNull(e.snapshot().cards[0].stats);
        JSONObject blank=watching(8,7,"live");blank.remove("player");blank.remove("map");blank.remove("round");
        e.ingest(0,blank);ArenaState s=e.snapshot();assertEquals("stale_score",s.scene);
        assertEquals(8,s.ct);assertEquals("",s.team);assertEquals("",s.mvp);assertEquals(0,s.cards.length);
        now+=45000;e.ingest(0,blank);assertEquals("stale_score",e.snapshot().scene);
        now+=45001;e.ingest(0,blank);assertEquals("idle",e.snapshot().scene);
        e.ingest(0,watching(8,7,"live"));assertEquals("spectator",e.snapshot().scene);
        now+=15001;assertEquals("stale_score",e.snapshot().scene);
        now+=75000;assertEquals("idle",e.snapshot().scene);
    }
    @Test public void explicitMenuAndConflictingPartialMapClearCachedScore() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"live",8,7,0));
        JSONObject menu=watching(8,7,"live");menu.getJSONObject("player").put("activity","menu");
        e.ingest(0,menu);assertEquals("idle",e.snapshot().scene);
        JSONObject missing=watching(8,7,"live");missing.remove("map");missing.remove("player");
        e.ingest(0,missing);assertEquals("idle",e.snapshot().scene);
        e.ingest(0,packet(0,"live",8,7,0));
        JSONObject changed=watching(8,7,"live");changed.getJSONObject("map").put("name","de_nuke").remove("team_ct");
        e.ingest(0,changed);assertEquals("idle",e.snapshot().scene);
    }
    @Test public void diagnosticsDoNotExposeRawDataOrCredentials() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);JSONObject p=watching(8,7,"live");
        p.getJSONObject("player").put("name","PRIVATE_NAME").put("activity","PRIVATE_OTHER");
        e.ingest(0,p);String report=e.diagnosticReport();
        assertTrue(report.contains("public score only"));assertTrue(report.contains("activity=other"));
        assertFalse(report.contains("PRIVATE"));assertFalse(report.contains(cfg.ids[0]));assertFalse(report.contains(cfg.tokens[0]));
        assertFalse(report.contains("de_mirage"));assertFalse(report.contains("planted"));
    }
    @Test public void secondaryRequiresMatchingRoundAndOptIn() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"over",2,0,0));e.ingest(1,packet(1,"over",1,0,0));assertNull(e.snapshot().cards[1].stats);
        DirectConfig no=new DirectConfig(cfg.names,cfg.ids,cfg.tokens,false);
        e=new DirectEngine(no,()->now);e.ingest(0,packet(0,"over",2,0,0));e.ingest(1,packet(1,"over",2,0,0));assertEquals(1,e.snapshot().cards.length);
    }
    private HttpURLConnection request(int port,String path,String content) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL("http://127.0.0.1:"+port+path).openConnection();
        c.setConnectTimeout(2000);c.setReadTimeout(2000);
        if(content!=null){c.setRequestMethod("POST");c.setDoOutput(true);byte[] b=content.getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(b.length);try(OutputStream out=c.getOutputStream()){out.write(b);}}
        return c;
    }
    @Test public void realHttpIngressAndConfigurationGate() throws Exception {
        try(DirectServer server=new DirectServer(cfg,"127.0.0.1",0,()->now)){
            java.util.concurrent.atomic.AtomicInteger deliveries=new java.util.concurrent.atomic.AtomicInteger();server.onChange(deliveries::incrementAndGet);
            server.setup("testcode");server.start();
            for(int i=0;i<100&&!"LISTENING".equals(server.status);i++)Thread.sleep(20);
            assertEquals("LISTENING",server.status);int port=server.boundPort();
            HttpURLConnection c=request(port,"/setup/testcode/primary",null);
            assertEquals(200,c.getResponseCode());String text=new String(c.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
            assertTrue(text.contains(cfg.tokens[0]));assertFalse(text.contains(cfg.tokens[1]));assertFalse(text.contains("allplayers"));c.disconnect();
            c=request(port,"/setup/wrong/primary",null);assertEquals(404,c.getResponseCode());c.disconnect();
            c=request(port,"/setup/testcode/diagnostics",null);assertEquals(200,c.getResponseCode());
            assertTrue(new String(c.getInputStream().readAllBytes(),StandardCharsets.UTF_8).contains("receiver diagnostics"));c.disconnect();
            server.setup("");c=request(port,"/setup/testcode/primary",null);assertEquals(404,c.getResponseCode());c.disconnect();
            c=request(port,"/setup/testcode/diagnostics",null);assertEquals(404,c.getResponseCode());c.disconnect();
            c=request(port,"/gsi/primary",packet(0,"live",4,2,1).toString());assertEquals(200,c.getResponseCode());c.disconnect();
            assertEquals(4,server.engine.snapshot().ct);assertNull(server.engine.snapshot().cards[0].stats);assertTrue(deliveries.get()>=2);
            c=request(port,"/gsi/secondary",packet(0,"live",4,2,1).toString());assertEquals(403,c.getResponseCode());c.disconnect();
            c=request(port,"/api/v1/state",null);assertEquals(404,c.getResponseCode());c.disconnect();
        }
    }
    @Test public void onlyPublicRoundBombMilestones() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        JSONObject p=packet(0,"live",1,0,0);assertTrue(e.ingest(0,p));
        assertEquals("live",e.snapshot().scene); // separate bomb object is ignored
        p.getJSONObject("round").put("bomb","planted");assertTrue(e.ingest(0,p));
        assertEquals("bomb_planted",e.snapshot().scene);
        p.getJSONObject("round").put("bomb","defused");e.ingest(0,p);assertEquals("live",e.snapshot().scene);
        p.getJSONObject("round").put("phase","over");e.ingest(0,p);assertEquals("bomb_defused",e.snapshot().scene);
        p.getJSONObject("round").put("bomb","exploded");e.ingest(0,p);assertEquals("bomb_exploded",e.snapshot().scene);
    }
    private JSONObject testPayload(String scene) throws Exception {
        return new JSONObject().put("token",cfg.tokens[0]).put("scene",scene)
            .put("ct",8).put("t",7).put("round",16).put("team","T").put("map","de_ancient").put("mvp",2)
            .put("stats",new org.json.JSONArray("[[18,9,5,2],[14,11,7,1]]"));
    }
    @Test public void everySceneAndReplayAndInvalidData() throws Exception {
        TestScene test=new TestScene();
        for(String scene:ArenaState.SCENES){
            assertTrue(test.accept(testPayload(scene),cfg));
            ArenaState s=test.snapshot();assertEquals(scene,s.scene);assertEquals(16,s.round);assertEquals(ArenaState.scoreOnly(scene)?"":"T",s.team);
            if(ArenaState.scoreOnly(scene)){assertEquals(0,s.cards.length);assertEquals("",s.mvp);}
        }
        long id=test.snapshot().id;assertTrue(test.accept(testPayload("bomb_planted"),cfg));
        assertTrue(test.snapshot().id>id);assertEquals("",test.snapshot().mvp);
        assertFalse(test.accept(testPayload("not_a_scene"),cfg));
        assertFalse(test.accept(testPayload("live").put("ct",-1),cfg));
        assertFalse(test.accept(testPayload("live").put("round",1.5),cfg));
        assertEquals("bomb_planted",test.snapshot().scene);
    }
    @Test public void simulatorModeIsolatedAndAuthenticated() throws Exception {
        for(boolean testing:new boolean[]{false,true}){
            try(DirectServer server=new DirectServer(cfg,"127.0.0.1",0,()->now,testing)){
                server.start();for(int i=0;i<100&&!"LISTENING".equals(server.status);i++)Thread.sleep(20);
                int port=server.boundPort();assertTrue(port>0);
                HttpURLConnection c=request(port,"/test/primary",testPayload("bomb_planted").toString());
                assertEquals(testing?200:404,c.getResponseCode());c.disconnect();
                c=request(port,"/gsi/primary",packet(0,"live",4,2,1).toString());
                assertEquals(testing?404:200,c.getResponseCode());c.disconnect();
                if(testing){
                    assertEquals("bomb_planted",server.testScene.snapshot().scene);assertEquals("idle",server.engine.snapshot().scene);
                    c=request(port,"/test/secondary",testPayload("match_win").toString());assertEquals(403,c.getResponseCode());c.disconnect();
                    assertEquals("bomb_planted",server.testScene.snapshot().scene);
                    c=request(port,"/test/primary",testPayload("bad").toString());assertEquals(400,c.getResponseCode());c.disconnect();
                }else assertEquals("idle",server.testScene.snapshot().scene);
            }
        }
    }
    @Test public void broadcastRetainsOnlyVerifiedCountersAndHandlesBothDeadPublicResult() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"over",2,1,0));e.ingest(1,packet(1,"over",2,1,0));e.takeCues();
        JSONObject dead=watching(3,1,"over");
        dead.getJSONObject("map").put("round_wins",new JSONObject("{\"4\":\"ct_win_elimination\"}"));
        dead.getJSONObject("player").getJSONObject("match_stats").put("kills",999);
        e.ingest(0,dead);ArenaState state=e.snapshot();
        assertEquals("spectator",state.scene);assertEquals(0,state.cards.length);
        assertEquals(3,state.broadcast.cards[0].round);assertEquals(9,state.broadcast.cards[0].stats[0]);
        assertEquals(9,state.broadcast.cards[1].stats[0]);assertNull(state.broadcast.cards[0].loadout);
        assertEquals("round_result",state.broadcast.cue.type);
        assertEquals("ct_win",state.broadcast.cue.sound);
        assertEquals(1,e.takeCues().length);
        e.ingest(0,dead);assertEquals(0,e.takeCues().length);
    }
    @Test public void broadcastLateSecondaryMvpAtBuyPhase() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"freezetime",0,0,0));e.ingest(1,packet(1,"freezetime",0,0,0));
        e.ingest(0,packet(0,"over",1,0,0));e.ingest(1,packet(1,"over",1,0,0));e.takeCues();
        e.ingest(0,packet(0,"freezetime",1,0,0));e.ingest(1,packet(1,"freezetime",1,0,1));
        ArenaState state=e.snapshot();assertEquals("freeze",state.scene);
        assertEquals("mvp_secondary",state.broadcast.cue.sound);assertEquals(1,state.broadcast.cards[1].stats[3]);
        assertEquals(1,e.takeCues().length);
    }
    private void prime(DirectEngine e)throws Exception{
        e.ingest(0,packet(0,"freezetime",0,0,0));
        e.ingest(1,packet(1,"freezetime",0,0,0));e.takeCues();
    }
    private int mvpCues(DirectEngine e,String sound){
        int count=0;for(BroadcastFrame.Cue c:e.takeCues())if(c.type.equals("mvp")&&c.sound.equals(sound))count++;return count;
    }
    @Test public void secondaryMvpPlaysAtRoundEndWhilePrimarySpectates()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        e.ingest(0,watching(1,0,"over"));e.takeCues();
        e.ingest(1,packet(1,"over",1,0,1));
        assertEquals("spectator",e.snapshot().scene);
        assertEquals(1,mvpCues(e,"mvp_secondary"));
        e.ingest(1,packet(1,"freezetime",1,0,1));assertEquals(0,mvpCues(e,"mvp_secondary"));
    }
    @Test public void secondaryAheadOfPrimaryPublicScoreStillTriggersOnce()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        e.ingest(1,packet(1,"over",1,0,1));assertEquals(0,mvpCues(e,"mvp_secondary"));
        e.ingest(0,watching(1,0,"over"));assertEquals(1,mvpCues(e,"mvp_secondary"));
    }
    @Test public void ownIdentitySpectatingAtBoundaryCanConfirmMvp()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        JSONObject p=packet(0,"over",1,0,1);p.getJSONObject("player").put("activity","spectating");
        e.ingest(0,p);assertEquals(1,mvpCues(e,"mvp_primary"));
    }
    @Test public void pairedObservationConfirmsMvpButNotWatchedStats()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        JSONObject p=watching(1,0,"over");p.getJSONObject("player").put("team","CT").getJSONObject("match_stats").put("mvps",1).put("kills",999);
        e.ingest(0,p);assertEquals(1,mvpCues(e,"mvp_secondary"));
        assertEquals("spectator",e.snapshot().scene);assertEquals(9,e.snapshot().broadcast.cards[1].stats[0]);
        e.ingest(0,p);assertEquals(0,mvpCues(e,"mvp_secondary"));
        e.ingest(1,packet(1,"over",1,0,1));assertEquals(0,mvpCues(e,"mvp_secondary"));
    }
    @Test public void pairedPrimaryMvpConfirmedBySecondaryWhileBothViewsAreScoreOnly()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        e.ingest(0,watching(1,0,"over"));e.takeCues();
        JSONObject observed=packet(1,"over",1,0,1);
        observed.getJSONObject("player").put("steamid",cfg.ids[0]);
        e.ingest(1,observed);assertEquals(1,mvpCues(e,"mvp_primary"));
    }
    @Test public void wrongSideUnrelatedJumpAndLiveObservationCannotTriggerMvp()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        JSONObject p=watching(1,0,"over");p.getJSONObject("player").getJSONObject("match_stats").put("mvps",1);
        e.ingest(0,p);assertEquals(0,mvpCues(e,"mvp_secondary"));
        p.getJSONObject("player").put("team","CT").put("steamid","76561198000000009");
        e.ingest(0,p);assertEquals(0,mvpCues(e,"mvp_secondary"));
        p.getJSONObject("player").put("steamid",cfg.ids[1]).getJSONObject("match_stats").put("mvps",3);
        e.ingest(0,p);assertEquals(0,mvpCues(e,"mvp_secondary"));
        p.getJSONObject("round").put("phase","live");p.getJSONObject("player").getJSONObject("match_stats").put("mvps",1);
        e.ingest(0,p);assertEquals(0,mvpCues(e,"mvp_secondary"));
    }
    @Test public void spectatorMvpUnavailableFallsBackToOwnFreezeWithoutDuplicate()throws Exception{
        DirectEngine e=new DirectEngine(cfg,()->now);prime(e);
        JSONObject p=watching(1,0,"over");p.getJSONObject("player").put("steamid","76561198000000009");
        e.ingest(0,p);assertEquals(0,mvpCues(e,"mvp_primary"));
        e.ingest(0,packet(0,"freezetime",1,0,1));assertEquals(1,mvpCues(e,"mvp_primary"));
        e.ingest(0,packet(0,"freezetime",1,0,1));assertEquals(0,mvpCues(e,"mvp_primary"));
    }
    @Test public void sameTimestampScoreRollbackDoesNotRestartSession() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"live",4,3,0));long session=e.snapshot().broadcast.session;
        JSONObject rollback=packet(0,"live",3,3,0);
        rollback.getJSONObject("provider").put("timestamp",1007);
        assertFalse(e.ingest(0,rollback));assertEquals(4,e.snapshot().ct);assertEquals(session,e.snapshot().broadcast.session);
        assertTrue(e.diagnosticReport().contains("Ignored score regressions: 1"));
    }
    @Test public void zeroScoreRequiresConfirmedRestartAndNewSession() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,packet(0,"live",4,3,0));long session=e.snapshot().broadcast.session;
        JSONObject reset=packet(0,"freezetime",0,0,0);reset.getJSONObject("provider").put("timestamp",1008);
        assertFalse(e.ingest(0,reset));assertEquals(4,e.snapshot().ct);now+=500;
        assertTrue(e.ingest(0,reset));assertEquals(0,e.snapshot().ct);assertTrue(e.snapshot().broadcast.session>session);
    }
    @Test public void terminalMapPhaseSurvivesAbsentOwnIdentity() throws Exception {
        DirectEngine e=new DirectEngine(cfg,()->now);
        e.ingest(0,watching(12,7,"live"));
        JSONObject p=watching(13,7,"over");p.getJSONObject("map").put("phase","gameover");
        e.ingest(0,p);ArenaState s=e.snapshot();
        assertEquals("spectator",s.scene);assertEquals("gameover",s.broadcast.phase);
        assertEquals("CT MATCH VICTORY",s.broadcast.cue.title);assertEquals("",s.broadcast.cue.sound);
    }
}

