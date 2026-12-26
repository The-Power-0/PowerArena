package com.power.powerarena;

import org.json.JSONObject;
import java.util.Iterator;
import java.util.HashMap;
import java.util.Map;

/** Only the names of known primary/secondary weapons; no ammo, utility, skins or active state. */
final class Loadout {
    private static final Map<String,String> PRIMARY=new HashMap<>(),SECONDARY=new HashMap<>();
    static{
        add(PRIMARY,"ak47:AK-47,m4a1:M4A4,m4a1_silencer:M4A1-S,awp:AWP,ssg08:SSG 08,aug:AUG,sg556:SG 553,famas:FAMAS,galilar:Galil AR,g3sg1:G3SG1,scar20:SCAR-20,mp9:MP9,mac10:MAC-10,mp7:MP7,mp5sd:MP5-SD,ump45:UMP-45,p90:P90,bizon:PP-Bizon,nova:Nova,xm1014:XM1014,mag7:MAG-7,sawedoff:Sawed-Off,m249:M249,negev:Negev");
        add(SECONDARY,"glock:Glock-18,hkp2000:P2000,usp_silencer:USP-S,p250:P250,elite:Dual Berettas,fiveseven:Five-SeveN,tec9:Tec-9,cz75a:CZ75-Auto,deagle:Desert Eagle,revolver:R8 Revolver");
    }
    private static void add(Map<String,String> map,String entries){
        for(String s:entries.split(",")){String[] kv=s.split(":",2);map.put("weapon_"+kv[0],kv[1]);}
    }
    final String primary,secondary;
    private Loadout(String p,String s){primary=p;secondary=s;}
    static Loadout of(String p,String s){
        String a=PRIMARY.get(p),b=SECONDARY.get(s);
        return new Loadout(a==null?"":a,b==null?"":b);
    }
    static Loadout read(JSONObject weapons){
        if(weapons==null||weapons.length()>32)return null;
        String primary="",secondary="";
        Iterator<String> keys=weapons.keys();
        while(keys.hasNext()){
            JSONObject item=weapons.optJSONObject(keys.next());if(item==null)continue;
            String key=item.optString("name","");
            String p=PRIMARY.get(key),s=SECONDARY.get(key);
            // Deterministic ordering if a malformed packet lists multiple weapons in a slot.
            if(p!=null&&(primary.isEmpty()||p.compareTo(primary)<0))primary=p;
            if(s!=null&&(secondary.isEmpty()||s.compareTo(secondary)<0))secondary=s;
        }
        return new Loadout(primary,secondary);
    }
    boolean same(Loadout b){return b!=null&&primary.equals(b.primary)&&secondary.equals(b.secondary);}
}
