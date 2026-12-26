package com.power.powerarena;

/** Two consecutive verified boundary samples per player, never live counters.
 * A late update at the same round merges known fields without losing the prior baseline.
 */
final class CompletedLedger {
    private int round=-1,previousRound=-1;
    private int[] stats,previous;
    void clear(){round=previousRound=-1;stats=previous=null;}
    int round(){return round;}
    int[] stats(){return stats==null?null:stats.clone();}
    void capture(int next,int[] values){
        if(values==null||values.length!=4||next<0||next<round)return;
        if(next>round){
            previousRound=round;previous=stats;
            round=next;stats=new int[]{-1,-1,-1,-1};
        }
        for(int i=0;i<4;i++){
            int value=values[i];
            if(value<0||value>9999)continue;
            // Match counters are cumulative. A correction must not manufacture a milestone.
            if((previousRound==round-1&&previous!=null&&previous[i]>=0&&value<previous[i])||
                (stats[i]>=0&&value<stats[i]))continue;
            stats[i]=value;
        }
    }
    boolean validatesObservedMvp(int next,int value){
        if(value<0||value>9999)return false;
        if(round==next-1&&stats!=null&&stats[3]>=0)return value==stats[3]+1;
        return round==next&&previousRound==next-1&&previous!=null&&previous[3]>=0&&
            stats!=null&&stats[3]<=value&&value==previous[3]+1;
    }
    int delta(int field){
        if(stats==null||previous==null||previousRound!=round-1||stats[field]<0||previous[field]<0)return -1;
        return stats[field]-previous[field];
    }
}
