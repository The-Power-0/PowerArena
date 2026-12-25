package com.power.powerarena;
import org.junit.Test;
import static org.junit.Assert.*;
public class MapThemeTest {
    @Test public void distinctKnownMapsAndSafeFallback(){
        String[] maps={"de_mirage","de_dust2","de_ancient","de_inferno","de_nuke","de_anubis","de_vertigo","de_overpass","de_train","de_cache"};
        java.util.Set<MapTheme> distinct=new java.util.HashSet<>();
        for(String map:maps)assertTrue(distinct.add(MapTheme.from(map)));
        assertEquals(MapTheme.MIRAGE,MapTheme.from("DE_MIRAGE"));
        assertEquals(MapTheme.ARENA,MapTheme.from("unknown"));
        assertEquals(MapTheme.ARENA,MapTheme.from(null));
    }
}
