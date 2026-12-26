package com.power.powerarena;

import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class DirectConfig {
    static final int PORT=8787;
    static final String[] SLOTS={"primary","secondary"};
    final String[] names, ids, tokens;
    final boolean shared;
    DirectConfig(String[] names,String[] ids,String[] tokens,boolean shared){
        if(names.length!=2||ids.length!=2||tokens.length!=2)throw new IllegalArgumentException("Two player slots required.");
        for(int i=0;i<2;i++){
            if(!names[i].matches("[\\p{L}\\p{N} .'-]{1,24}"))throw new IllegalArgumentException("Names: 1–24 letters, numbers or spaces.");
            if(!ids[i].matches("[0-9]{17}"))throw new IllegalArgumentException("Enter both 17-digit SteamID64 values.");
            if(!tokens[i].matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid pairing token.");
        }
        if(ids[0].equals(ids[1])||tokens[0].equals(tokens[1]))throw new IllegalArgumentException("Players need distinct Steam accounts.");
        this.names=names.clone();this.ids=ids.clone();this.tokens=tokens.clone();this.shared=shared;
    }
    static String random(int bytes){
        byte[] v=new byte[bytes];new SecureRandom().nextBytes(v);
        char[] out=new char[bytes*2], hex="0123456789abcdef".toCharArray();
        for(int i=0;i<bytes;i++){out[2*i]=hex[(v[i]&255)>>>4];out[2*i+1]=hex[v[i]&15];}
        return new String(out);
    }
    static boolean equal(String a,String b){
        return a!=null&&b!=null&&MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8));
    }
    String cfg(String host,int slot){
        if(!host.matches("[0-9.]+"))throw new IllegalArgumentException("IPv4 required");
        return "\"PowerArena\"\n{\n    \"uri\" \"http://"+host+":"+PORT+"/gsi/"+SLOTS[slot]+"\"\n"+
            "    \"timeout\" \"1.0\"\n    \"buffer\" \"0.1\"\n    \"throttle\" \"0.2\"\n    \"heartbeat\" \"5.0\"\n"+
            "    \"auth\"\n    {\n        \"token\" \""+tokens[slot]+"\"\n    }\n"+
            "    \"data\"\n    {\n        \"provider\" \"1\"\n        \"map\" \"1\"\n        \"round\" \"1\"\n        \"player_id\" \"1\"\n        \"player_match_stats\" \"1\"\n        \"map_round_wins\" \"1\"\n        \"player_weapons\" \"1\"\n    }\n}\n";
    }
}
