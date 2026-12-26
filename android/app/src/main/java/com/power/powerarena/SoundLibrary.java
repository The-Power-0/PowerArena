package com.power.powerarena;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** Versioned private library. Packs are streamed to a staging directory and validated before activation. */
final class SoundLibrary {
    static final int FILE_LIMIT=8*1024*1024, PACK_LIMIT=128*1024*1024, MANIFEST_LIMIT=512*1024, MAX_CLIPS=512;
    static final String FORMAT="PowerArena Sound Studio";
    static final Set<String> EVENTS=new HashSet<>(Arrays.asList("round_start","ct_win","t_win","bomb_planted","bomb_defused","bomb_exploded","round_draw","round_result_win","round_result_loss","last_round_half","side_switch_ct","side_switch_t","match_final","match_win","match_loss","match_draw","player_milestone","mvp_primary","mvp_secondary","map_intro","intermission"));
    static final Set<String> PENDING=new HashSet<>(Arrays.asList("match_found","match_accepted","rank_reveal","countdown_tick","countdown_finished"));
    private final File root,active,backup;
    private List<Clip> clips=new ArrayList<>();
    private final Map<String,List<Clip>> pools=new HashMap<>();
    private final Map<String,ArrayDeque<Clip>> bags=new HashMap<>();
    private final Map<String,String> previous=new HashMap<>();
    private final Random rng=new Random();
    private int announcer=75,voice=75,music=75;
    private String ctAgent="",tAgent="";
    static final class Clip {
        final String path,event,category,team,agent,sha,key; final int bytes; final File file; final double gain;
        Clip(File dir,JSONObject j)throws JSONException,IOException{
            path=j.getString("path");event=j.getString("event");category=j.getString("category");team=j.optString("team","");agent=j.optString("agent","");
            sha=j.getString("sha256");long size=j.getLong("bytes");
            if(size<12||size>FILE_LIMIT||!sha.matches("[0-9a-f]{64}"))throw new IOException("Invalid clip metadata");
            bytes=(int)size;double g=j.optDouble("gain",1.0);gain=Double.isNaN(g)||Double.isInfinite(g)?1.0:Math.max(.25,Math.min(2.0,g));
            if(!path.matches("[a-z0-9_./-]{1,220}")||path.contains(".."))throw new IOException("Invalid clip path");
            String[] p=path.split("/",-1);String name=p[p.length-1],ext=name.substring(name.lastIndexOf('.')+1);
            if(!extension(ext))throw new IOException("Unsupported audio format");
            String stem=name.substring(0,name.lastIndexOf('.'));
            if(category.equals("voices")){
                if(!event.equals("round_start")||!Arrays.asList("ct","t").contains(team)||!agent.matches("[a-z0-9_]{1,64}")||
                   !stem.matches("round_start_[0-9]{2,4}")||!path.equals("voices/round_start/"+team+"/"+agent+"/"+name))throw new IOException("Invalid voice path");
                key="round_start/"+team;
            }else if(category.equals("events")||category.equals("pending")){
                if(!(category.equals("events")?EVENTS:PENDING).contains(event)||!team.isEmpty()||!agent.isEmpty()||
                   !(stem.equals(event)||stem.matches(event+"_[0-9]{2,4}"))||!path.equals(category+"/"+event+"/"+name))throw new IOException("Invalid event path");
                key=category.equals("events")?event:"";
            }else throw new IOException("Unknown clip category");
            file=new File(dir,path);
        }
    }
    SoundLibrary(File root)throws IOException{
        this.root=root;active=new File(root,"active");backup=new File(root,"previous");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create audio library");
        if(!active.exists()&&backup.exists()&&!backup.renameTo(active))throw new IOException("Cannot recover previous library");
        if(backup.exists())delete(backup);
        File[] old=root.listFiles((d,n)->n.startsWith("stage-")||n.startsWith("incoming-"));if(old!=null)for(File f:old)delete(f);
        if(active.isDirectory()){
            try{load(parse(readFile(new File(active,"manifest.json"),MANIFEST_LIMIT),active));}
            catch(Exception e){clips.clear();pools.clear();}
        }
        try{applySettings(new JSONObject(new String(readFile(new File(root,"settings.json"),4096),StandardCharsets.UTF_8)));}catch(Exception ignored){}
    }
    static boolean extension(String s){return Arrays.asList("mp3","wav","ogg","flac","m4a").contains(s);}
    static boolean audio(byte[] b,String ext){
        if(b.length<12)return false;
        switch(ext){
            case "wav":return ascii(b,0,"RIFF")&&ascii(b,8,"WAVE");
            case "ogg":return ascii(b,0,"OggS");
            case "flac":return ascii(b,0,"fLaC");
            case "m4a":return ascii(b,4,"ftyp");
            case "mp3":return ascii(b,0,"ID3")||((b[0]&255)==255&&(b[1]&224)==224);
            default:return false;
        }
    }
    private static boolean ascii(byte[] b,int pos,String s){if(b.length<pos+s.length())return false;for(int i=0;i<s.length();i++)if(b[pos+i]!=(byte)s.charAt(i))return false;return true;}
    private static byte[] bounded(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;){if(n==0)continue;if(out.size()+n>max)throw new IOException("Size limit exceeded");out.write(b,0,n);}return out.toByteArray();
    }
    private static byte[] readFile(File f,int max)throws IOException{try(InputStream in=new FileInputStream(f)){return bounded(in,max);}}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    private static List<Clip> parse(byte[] data,File dir)throws IOException{
        try{
            JSONObject j=new JSONObject(new String(data,StandardCharsets.UTF_8).replaceFirst("^\uFEFF",""));
            if(!FORMAT.equals(j.getString("format"))||j.getInt("schema_version")!=2)throw new IOException("Only Sound Studio v2 packs are supported");
            JSONArray arr=j.getJSONArray("clips");if(arr.length()<1||arr.length()>MAX_CLIPS||j.getInt("total_clips")!=arr.length())throw new IOException("Invalid clip count");
            ArrayList<Clip> list=new ArrayList<>();HashSet<String> seen=new HashSet<>();long total=0;
            for(int i=0;i<arr.length();i++){Clip c=new Clip(dir,arr.getJSONObject(i));if(!seen.add(c.path))throw new IOException("Duplicate clip");total+=c.bytes;if(total>PACK_LIMIT)throw new IOException("Pack too large");list.add(c);}
            return list;
        }catch(JSONException|IllegalArgumentException e){throw new IOException("Invalid v2 manifest",e);}
    }
    private void load(List<Clip> list)throws IOException{
        Map<String,List<Clip>> next=new HashMap<>();
        for(Clip c:list){if(!c.file.isFile()||c.file.length()!=c.bytes)throw new IOException("Missing clip");if(!c.key.isEmpty()){List<Clip> pool=next.get(c.key);if(pool==null){pool=new ArrayList<>();next.put(c.key,pool);}pool.add(c);}}
        clips=list;pools.clear();pools.putAll(next);bags.clear();previous.clear();
    }
    synchronized boolean present(String key){List<Clip> l=pools.get(key);return l!=null&&!l.isEmpty();}
    synchronized Clip preview(String index){try{int i=Integer.parseInt(index);return i>=0&&i<clips.size()?clips.get(i):null;}catch(NumberFormatException e){return null;}}
    synchronized Clip select(String key){
        List<Clip> source=pools.get(key);if(source==null||source.isEmpty())return null;
        String agent=key.equals("round_start/ct")?ctAgent:key.equals("round_start/t")?tAgent:"";
        List<Clip> chosen=new ArrayList<>();if(!agent.isEmpty())for(Clip c:source)if(agent.equals(c.agent))chosen.add(c);
        if(chosen.isEmpty())chosen=source;
        ArrayDeque<Clip> bag=bags.get(key);
        if(bag==null||bag.isEmpty()){
            List<Clip> order=new ArrayList<>(chosen);Collections.shuffle(order,rng);
            if(order.size()>1&&order.get(0).path.equals(previous.get(key)))Collections.swap(order,0,1);
            bag=new ArrayDeque<>(order);bags.put(key,bag);
        }
        Clip c=bag.removeFirst();previous.put(key,c.path);return c;
    }
    synchronized float volume(Clip c){return (float)Math.min(1.0,(c.category.equals("voices")?voice:c.event.startsWith("mvp_")?music:announcer)/100.0*c.gain);}
    private static int level(JSONObject j,String name,int old){return Math.max(0,Math.min(100,j.optInt(name,old)));}
    private static String agent(JSONObject j,String name,String old){String v=j.optString(name,old);return v.matches("[a-z0-9_]{0,64}")?v:old;}
    private void applySettings(JSONObject j){announcer=level(j,"announcer",announcer);voice=level(j,"voice",voice);music=level(j,"music",music);ctAgent=agent(j,"ctAgent",ctAgent);tAgent=agent(j,"tAgent",tAgent);bags.clear();}
    private JSONObject preferences()throws JSONException{return new JSONObject().put("announcer",announcer).put("voice",voice).put("music",music).put("ctAgent",ctAgent).put("tAgent",tAgent);}
    synchronized void settings(byte[] data)throws IOException{
        try{JSONObject j=new JSONObject(new String(data,StandardCharsets.UTF_8));applySettings(j);File tmp=new File(root,"settings.tmp");
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(preferences().toString().getBytes(StandardCharsets.UTF_8));}
            if(!tmp.renameTo(new File(root,"settings.json")))throw new IOException("Cannot save settings");
        }catch(JSONException e){throw new IOException("Invalid audio settings",e);}
    }
    synchronized String inventory(){
        try{JSONArray arr=new JSONArray();for(int i=0;i<clips.size();i++){Clip c=clips.get(i);arr.put(new JSONObject().put("id",i).put("path",c.path).put("category",c.category).put("event",c.event).put("team",c.team).put("agent",c.agent).put("bytes",c.bytes));}
            return new JSONObject().put("schema_version",2).put("clips",arr).put("settings",preferences()).toString();
        }catch(JSONException e){return "{}";}
    }
    private static void delete(File f){if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File c:a)delete(c);}f.delete();}
    File incoming()throws IOException{return File.createTempFile("incoming-",".tmp",root);}
    synchronized void importPack(InputStream in)throws IOException{
        File stage=File.createTempFile("stage-",".tmp",root);if(!stage.delete()||!stage.mkdir())throw new IOException("Cannot stage pack");
        try(ZipInputStream zip=new ZipInputStream(in)){
            ZipEntry e=zip.getNextEntry();if(e==null||!e.getName().equals("manifest.json")||e.isDirectory())throw new IOException("v2 manifest must be first");
            byte[] manifest=bounded(zip,MANIFEST_LIMIT);List<Clip> entries=parse(manifest,stage);Map<String,Clip> pending=new HashMap<>();for(Clip c:entries)pending.put(c.path,c);
            try(FileOutputStream f=new FileOutputStream(new File(stage,"manifest.json"))){f.write(manifest);}
            for(;(e=zip.getNextEntry())!=null;){
                Clip c=pending.remove(e.getName());if(c==null||e.isDirectory())throw new IOException("Unexpected ZIP entry");
                byte[] bytes=bounded(zip,c.bytes);String ext=c.path.substring(c.path.lastIndexOf('.')+1);
                if(bytes.length!=c.bytes||!audio(bytes,ext)||!c.sha.equals(hex(MessageDigest.getInstance("SHA-256").digest(bytes))))throw new IOException("Audio hash or format mismatch");
                File parent=c.file.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create audio folder");
                try(FileOutputStream f=new FileOutputStream(c.file)){f.write(bytes);}
            }
            if(!pending.isEmpty())throw new IOException("Missing audio entries");
            // Complete validation precedes activation. Previous installation is recoverable on restart.
            if(backup.exists()){delete(backup);if(backup.exists())throw new IOException("Cannot clear backup");}
            if(active.exists()&&!active.renameTo(backup))throw new IOException("Cannot backup current pack");
            if(!stage.renameTo(active)){if(backup.exists())backup.renameTo(active);throw new IOException("Cannot activate pack");}
            try{load(parse(manifest,active));}catch(IOException failure){delete(active);backup.renameTo(active);throw failure;}
            if(backup.exists())delete(backup);
        }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}finally{if(stage.exists())delete(stage);}
    }
    synchronized void clear()throws IOException{delete(active);if(active.exists())throw new IOException("Cannot clear pack");delete(backup);clips.clear();pools.clear();bags.clear();previous.clear();}
}
