package com.power.powerarena;

/** Time-based, deterministic presentation math. Never uses a game clock. */
final class CinematicMotion {
    private CinematicMotion(){}
    static float clamp(float v){return Math.max(0f,Math.min(1f,v));}
    static float smooth(float v){v=clamp(v);return v*v*(3-2*v);}
    static float enter(float age,float duration){return smooth(age/duration);}
    static float pulse(float age,float duration){
        if(age<0||age>=duration)return 0;
        return smooth(age/.22f)*(1-smooth((age-.22f)/(duration-.22f)));
    }
    static float cycle(float time,float seconds){
        float phase=time/seconds;
        return phase-(float)Math.floor(phase);
    }
    static float wave(float time,float seconds,float phase){
        return (float)Math.sin(2*Math.PI*(cycle(time,seconds)+phase));
    }
    // Ordinary rounds are deliberately less intense than special moments.
    static float energy(String scene,String hype,boolean mvp){
        if(scene.equals("idle"))return .12f;
        if(scene.equals("match_win"))return 1f;
        if(scene.equals("match_loss")||scene.equals("match_draw"))return .50f;
        if(scene.equals("intermission"))return .65f;
        if(scene.equals("round_win")){
            if(hype.contains("COMEBACK")||hype.contains("WIN STREAK"))return .88f;
            return mvp?.76f:.55f;
        }
        if(mvp)return .70f;
        if(scene.equals("bomb_defused")||scene.equals("bomb_exploded"))return .60f;
        if(scene.equals("bomb_planted"))return .48f;
        if(scene.equals("round_loss")||scene.equals("round_over"))return .34f;
        if(scene.equals("freeze")||scene.equals("warmup"))return .25f;
        return .18f;
    }
    static int particles(int intensity,boolean lowPower,float energy){
        int cap=lowPower?12:intensity==2?76:36;
        return Math.round(cap*clamp(energy));
    }
}
