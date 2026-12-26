package com.power.powerarena;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.zip.*;
import static org.junit.Assert.*;

public class SoundLibraryTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    private static byte[] wav(){return new byte[]{'R','I','F','F',0,0,0,0,'W','A','V','E'};}
    private byte[] pack(String... names)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(b)){
            z.putNextEntry(new ZipEntry("format.txt"));z.write(SoundLibrary.FORMAT.getBytes("UTF-8"));z.closeEntry();
            for(String name:names){z.putNextEntry(new ZipEntry(name));z.write(wav());z.closeEntry();}
        }
        return b.toByteArray();
    }
    @Test public void importAndRemove()throws Exception{
        File root=tmp.newFolder();SoundLibrary lib=new SoundLibrary(root);
        lib.importPack(new ByteArrayInputStream(pack("ct_win.wav","mvp_primary.wav")));
        assertTrue(lib.present("ct_win"));assertTrue(lib.present("mvp_primary"));
        lib.remove("ct_win");assertFalse(lib.present("ct_win"));assertTrue(new SoundLibrary(root).present("mvp_primary"));
    }
    @Test public void rejectsTraversalBeforeInstalling()throws Exception{
        SoundLibrary lib=new SoundLibrary(tmp.newFolder());
        try{lib.importPack(new ByteArrayInputStream(pack("ct_win.wav","../escape.wav")));fail();}
        catch(IOException expected){}
        assertFalse(lib.present("ct_win"));
    }
    @Test public void rejectsInvalidOrDuplicateSlot()throws Exception{
        SoundLibrary lib=new SoundLibrary(tmp.newFolder());
        try{lib.upload("ct_win","mp3",wav());fail();}catch(IOException expected){}
        try{lib.importPack(new ByteArrayInputStream(pack("ct_win.wav","ct_win.mp3")));fail();}catch(IOException expected){}
        assertFalse(lib.present("ct_win"));
    }
}
