package com.power.powerarena;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
public class MatchTimelineTest {
    @Test public void unknownGapsBackfillAndReset() throws Exception {
        MatchTimeline t=new MatchTimeline();
        t.update("de_mirage","competitive","live","CT",3,2,"",null);
        assertEquals("?????",t.history());
        t.update("de_mirage","competitive","live","CT",4,2,"",null);
        assertEquals("?????C",t.history());
        t.update("de_mirage","competitive","live","CT",4,2,"",new JSONObject("{\"1\":\"ct_win_elimination\",\"2\":\"t_win_bomb\",\"7\":\"ct_win_defuse\"}"));
        assertEquals("CT???C",t.history());
        t.update("de_mirage","competitive","intermission","T",2,4,"",null);
        assertEquals("CT???C",t.history());
        t.update("de_mirage","competitive","live","T",3,4,"",null);
        assertEquals("CT???C?",t.history());
        t.update("de_nuke","competitive","live","CT",0,0,"",null);
        assertEquals("",t.history());
    }
    @Test public void explicitPublicWinnerDuringNeutralView(){
        MatchTimeline t=new MatchTimeline();
        t.update("de_mirage","competitive","live","",0,0,"",null);
        t.update("de_mirage","competitive","live","",0,1,"T",null);
        t.update("de_mirage","competitive","live","",0,1,"T",null);
        assertEquals("T",t.history());
        t.update("de_mirage","competitive","live","",2,1,"",null);
        assertEquals("T??",t.history());
    }
}
