package com.power.powerarena;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Private local media store. No server-side downloads or game archive extraction. */
final class SoundLibrary {
    static final int FILE_LIMIT=8*1024*1024, PACK_LIMIT=32*1024*1024;
    static final String[] EVENTS={"round_start","ct_win","t_win","bomb_planted","bomb_defused","bomb_exploded","match_win","match_loss","match_draw","mvp_primary","mvp_secondary"};
    static final String FORMAT="PowerArena SoundPack v1";
    private final File root;
    SoundLibrary(File root)throws IOException {
        this.root=root;
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create audio library");
        File[] stale=root.listFiles((dir,name)->name.startsWith("audio-")&&name.endsWith(".tmp"));
        if(stale!=null)for(File f:stale)f.delete();
    }
    static boolean event(String s){return Arrays.asList(EVENTS).contains(s);}
    static boolean extension(String s){return Arrays.asList("mp3","wav","ogg","flac","m4a").contains(s);}
    synchronized File file(String slot){return event(slot)?new File(root,slot):null;}
    synchronized boolean present(String slot){File f=file(slot);return f!=null&&f.isFile();}
    synchronized String inventory(){
        StringBuilder b=new StringBuilder("{");
        for(String s:EVENTS){if(b.length()>1)b.append(',');b.append('"').append(s).append("\":").append(present(s));}
        return b.append('}').toString();
    }
    private static byte[] bounded(InputStream in,int limit)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];
        for(int n;(n=in.read(buffer))!=-1;){if(n==0)continue;if(out.size()+n>limit)throw new IOException("Audio size limit exceeded");out.write(buffer,0,n);}
        return out.toByteArray();
    }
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
    private static boolean ascii(byte[] b,int pos,String s){
        if(b.length<pos+s.length())return false;
        for(int i=0;i<s.length();i++)if(b[pos+i]!=(byte)s.charAt(i))return false;
        return true;
    }
    private void validate(byte[] bytes,String ext)throws IOException{
        if(bytes.length>FILE_LIMIT||!audio(bytes,ext))throw new IOException("Invalid or unsupported audio file");
    }
    synchronized void upload(String slot,String ext,byte[] bytes)throws IOException{
        if(!event(slot)||!extension(ext))throw new IOException("Unknown audio slot");
        validate(bytes,ext);install(Collections.singletonMap(slot,bytes));
    }
    synchronized void remove(String slot)throws IOException {
        File f=file(slot);if(f==null)throw new IOException("Unknown audio slot");
        if(f.exists()&&!f.delete())throw new IOException("Cannot remove file");
    }
    synchronized void importPack(InputStream in)throws IOException {
        Map<String,byte[]> files=new LinkedHashMap<>();boolean manifest=false;int total=0,entries=0;
        try(ZipInputStream zip=new ZipInputStream(in)){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(++entries>EVENTS.length+1||e.isDirectory())throw new IOException("Unexpected ZIP entry");
                String name=e.getName();
                if(name.equals("format.txt")){
                    if(manifest||!FORMAT.equals(new String(bounded(zip,128),java.nio.charset.StandardCharsets.UTF_8).trim()))
                        throw new IOException("Unsupported pack format");
                    manifest=true;continue;
                }
                String[] parts=name.split("\\.",-1);
                if(parts.length!=2||!event(parts[0])||!extension(parts[1])||files.containsKey(parts[0]))
                    throw new IOException("Invalid or duplicate pack entry");
                byte[] data=bounded(zip,FILE_LIMIT);total+=data.length;
                if(total>PACK_LIMIT)throw new IOException("Pack exceeds size limit");
                validate(data,parts[1]);files.put(parts[0],data);
            }
        }
        if(!manifest||files.isEmpty())throw new IOException("Empty or unsupported sound pack");
        install(files);
    }
    // Fully validate the pack before replacing anything. Stage each file before atomic rename.
    private void install(Map<String,byte[]> files)throws IOException{
        Map<File,File> staged=new LinkedHashMap<>();
        try{
            for(Map.Entry<String,byte[]> e:files.entrySet()){
                File tmp=File.createTempFile("audio-",".tmp",root);staged.put(tmp,file(e.getKey()));
                try(FileOutputStream out=new FileOutputStream(tmp)){out.write(e.getValue());out.getFD().sync();}
            }
            for(Map.Entry<File,File> entry:staged.entrySet())
                if(!entry.getKey().renameTo(entry.getValue()))throw new IOException("Unable to save audio");
        }finally{for(File f:staged.keySet())if(f.exists())f.delete();}
    }
}
