package com.power.powerarena;

/** Conservative adaptive target based on observed draw CPU time and frame cadence.
 * Not a GPU measurement. Fixed profiles never silently change. */
final class RenderGovernor {
    private String profile="Auto";
    private int target=30,good,bad;
    void configure(String p){
        if(!p.equals("Auto")&&!p.equals("20")&&!p.equals("30")&&!p.equals("60"))p="Auto";
        if(profile.equals(p))return;
        profile=p;target=p.equals("Auto")?30:Integer.parseInt(p);good=bad=0;
    }
    int target(){return target;}
    void sample(float drawMs,float intervalMs){
        if(!profile.equals("Auto")||intervalMs<=0||intervalMs>250)return;
        float budget=1000f/target;
        if(drawMs>budget*.80f||intervalMs>budget*1.45f){good=0;bad++;}
        else if(drawMs<budget*.32f&&intervalMs<budget*1.15f){bad=0;good++;}
        else {good=bad=0;}
        if(bad>=12){target=target==60?30:20;good=bad=0;}
        // At least about four seconds of stable frames before increasing.
        if(good>=150){target=target==20?30:60;good=bad=0;}
    }
}
