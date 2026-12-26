package com.power.powerarena;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

public class SoundLibraryTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    private static byte[] wav(){return new byte[]{'R','I','F','F',0,0,0,0,'W','A','V','E'};}
    private static String hash()throws Exception{StringBuilder s=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(wav()))s.append(String.format("%02x",b&255));return s.toString();}
    private static JSONObject clip(String path,String event,String category,String team,String agent)throws Exception{return new JSONObject().put("path",path).put("event",event).put("category",category).put("team",team).put("agent",agent).put("bytes",wav().length).put("sha256",hash());}
    private static JSONObject event(String s)throws Exception{return clip("events/"+s+"/"+s+".wav",s,"events","","");}
    private static JSONObject voice(String team,String agent,int i)throws Exception{return clip("voices/round_start/"+team+"/"+agent+"/round_start_"+String.format("%02d",i)+".wav","round_start","voices",team,agent);}
    private byte[] pack(boolean corrupt,JSONObject... clips)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(b)){
            z.putNextEntry(new ZipEntry("manifest.json"));z.write(new JSONObject().put("format",SoundLibrary.FORMAT).put("schema_version",2).put("total_clips",clips.length).put("clips",new JSONArray(Arrays.asList(clips))).toString().getBytes("UTF-8"));z.closeEntry();
            for(JSONObject c:clips){z.putNextEntry(new ZipEntry(c.getString("path")));byte[] data=wav();if(corrupt)data[4]=1;z.write(data);z.closeEntry();}
        }return b.toByteArray();
    }
    private void load(SoundLibrary lib,JSONObject... list)throws Exception{lib.importPack(new ByteArrayInputStream(pack(false,list)));}
    @Test public void poolRotationPersistsAndRespectsTeam()throws Exception{
        File root=tmp.newFolder();SoundLibrary lib=new SoundLibrary(root);
        load(lib,event("ct_win"),voice("ct","a",1),voice("ct","a",2),voice("t","b",1));
        String a=lib.select("round_start/ct").path,b=lib.select("round_start/ct").path;
        assertNotEquals(a,b);assertNotEquals(b,lib.select("round_start/ct").path);
        assertEquals("t",lib.select("round_start/t").team);assertTrue(new SoundLibrary(root).present("ct_win"));
        assertEquals(4,new JSONObject(lib.inventory()).getJSONArray("clips").length());
        lib.clear();assertFalse(lib.present("ct_win"));
    }
    @Test public void rejectsBadPackWithoutReplacingOldLibrary()throws Exception{
        SoundLibrary lib=new SoundLibrary(tmp.newFolder());load(lib,event("ct_win"));
        try{lib.importPack(new ByteArrayInputStream(pack(true,event("t_win"))));fail();}catch(IOException expected){}
        assertTrue(lib.present("ct_win"));assertFalse(lib.present("t_win"));
        JSONObject bad=event("t_win").put("path","../bad.wav");
        try{load(lib,bad);fail();}catch(IOException expected){}
        assertTrue(lib.present("ct_win"));
    }
    @Test public void settingsAndPendingAreSeparate()throws Exception{
        File root=tmp.newFolder();SoundLibrary lib=new SoundLibrary(root);
        load(lib,voice("ct","a",1),voice("ct","b",1),clip("pending/rank_reveal/rank_reveal.wav","rank_reveal","pending","",""));
        lib.settings("{\"ctAgent\":\"b\",\"voice\":40}".getBytes("UTF-8"));
        assertEquals("b",lib.select("round_start/ct").agent);assertEquals(.4f,lib.volume(lib.select("round_start/ct")),.001f);
        assertFalse(lib.present("rank_reveal"));assertNotNull(lib.preview("2"));assertEquals("b",new SoundLibrary(root).select("round_start/ct").agent);
    }
    @Test public void fullSizeManifestAndRouting()throws Exception{
        SoundLibrary lib=new SoundLibrary(tmp.newFolder());ArrayList<JSONObject> entries=new ArrayList<>();
        for(int i=1;i<=130;i++)entries.add(voice("ct","a",i));
        for(int i=1;i<=90;i++)entries.add(voice("t","b",i));entries.add(event("match_final"));
        load(lib,entries.toArray(new JSONObject[0]));
        BroadcastFrame.Cue cue=new BroadcastFrame.Cue(1,0,1000,"round_start","","","round_start",25,-1,1);
        ArenaState ct=new ArenaState("live",1,"de_test","competitive","CT",0,0,1,"",new ArenaState.Card[0]);
        ArenaState spec=new ArenaState("spectator",1,"de_test","competitive","",0,0,1,"",new ArenaState.Card[0]);
        assertEquals("round_start/ct",SoundRouting.route(cue,ct,lib));assertEquals("",SoundRouting.route(cue,spec,lib));
        BroadcastFrame.Cue end=new BroadcastFrame.Cue(2,0,1000,"match_final","","","match_win",100,-1,13);
        assertEquals("match_final",SoundRouting.route(end,ct,lib));
    }
}
