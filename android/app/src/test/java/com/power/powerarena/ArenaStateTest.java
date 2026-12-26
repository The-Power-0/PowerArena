package com.power.powerarena;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ArenaStateTest {
    private String sample(String scene, String mode) throws Exception {
        JSONObject o=new JSONObject("{\"scene_id\":4,\"map\":\"de_mirage\",\"game_mode\":\"competitive\",\"team\":\"CT\",\"score\":{\"CT\":9,\"T\":7},\"round\":16,\"mvp\":\"Player Two\",\"players\":[{\"name\":\"Player One\",\"stats\":{\"kills\":18,\"deaths\":10,\"assists\":4,\"mvps\":2}}]}");
        o.put("scene",scene);o.put("mode",mode);
        return o.toString();
    }
    @Test public void parseCompletedState() throws Exception {
        ArenaState s=ArenaState.parse(sample("round_win","competitive_conservative"));
        assertEquals(9,s.ct);assertEquals(7,s.t);assertEquals("Player Two",s.mvp);
        assertArrayEquals(new int[]{18,10,4,2},s.cards[0].stats);
    }
    @Test public void noMvpDuringLive() throws Exception {
        ArenaState s=ArenaState.parse(sample("live","competitive_conservative"));
        assertEquals("",s.mvp);
    }
    @Test public void spectatorProjectionStripsAllPlayerData() throws Exception {
        ArenaState s=ArenaState.parse(sample("spectator","competitive_conservative"));
        assertEquals("",s.team);assertEquals("",s.mvp);assertEquals(0,s.cards.length);assertEquals(9,s.ct);
    }
    @Test public void idleClearsState() throws Exception {
        ArenaState s=ArenaState.parse(sample("idle","competitive_conservative"));
        assertEquals(0,s.cards.length);assertEquals(0,s.ct);
    }
    @Test public void rejectUnexpectedModeOrScene() throws Exception {
        for(String[] pair:new String[][]{{"live","unrestricted"},{"raw","competitive_conservative"}}){
            try{ArenaState.parse(sample(pair[0],pair[1]));fail();}
            catch(IllegalArgumentException expected){}
        }
    }
}
