package com.power.powerarena;
import java.util.Locale;

/** Original ambient art families, not game maps or tactical geometry. */
enum MapTheme {
    ARENA(0x142033,0x070b14,0x376b9f,"Arena"),
    MIRAGE(0x654236,0x211b2c,0xe6a65d,"Desert dusk"),
    DUST(0x79523a,0x251e25,0xffc878,"Sandstorm"),
    ANCIENT(0x18443c,0x071b1c,0x56c89f,"Canopy"),
    INFERNO(0x713c32,0x231923,0xf3a360,"Ember village"),
    NUKE(0x273e52,0x0d1723,0x7cbad7,"Industrial"),
    ANUBIS(0x3f5551,0x16252d,0xd6b873,"River dusk"),
    VERTIGO(0x384158,0x111827,0x95a8f2,"Skyline"),
    OVERPASS(0x2e4547,0x121f27,0x7bb2a7,"Urban twilight"),
    TRAIN(0x423d4d,0x1c1c26,0xd18d63,"Rail yard"),
    CACHE(0x3e4946,0x171e22,0x93bd9f,"Warehouse");
    final int top,bottom,light;final String description;
    MapTheme(int t,int b,int l,String desc){top=t|0xff000000;bottom=b|0xff000000;light=l|0xff000000;description=desc;}
    static MapTheme from(String map){
        String s=map==null?"":map.toLowerCase(Locale.ROOT);
        switch(s){
            case "de_mirage":return MIRAGE;
            case "de_dust2":return DUST;
            case "de_ancient":return ANCIENT;
            case "de_inferno":return INFERNO;
            case "de_nuke":return NUKE;
            case "de_anubis":return ANUBIS;
            case "de_vertigo":return VERTIGO;
            case "de_overpass":return OVERPASS;
            case "de_train":return TRAIN;
            case "de_cache":return CACHE;
            default:return ARENA;
        }
    }
}
