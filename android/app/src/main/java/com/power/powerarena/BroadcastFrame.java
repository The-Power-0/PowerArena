package com.power.powerarena;

import java.util.Arrays;

/** Immutable, allowlisted production model. No live player or observer-only information. */
final class BroadcastFrame {
    static final class Cue {
        final long id,at,duration;
        final String type,title,detail,sound;
        final int priority,slot,round;
        Cue(long id,long at,long duration,String type,String title,String detail,String sound,int priority,int slot,int round){
            this.id=id;this.at=at;this.duration=duration;this.type=type;this.title=title;this.detail=detail;
            this.sound=sound;this.priority=priority;this.slot=slot;this.round=round;
        }
        boolean active(long now){return now>=at&&now-at<duration;}
    }
    static final class Card {
        final String name;
        final int round;
        final int[] stats;
        final Loadout loadout;
        Card(String name,int round,int[] stats,Loadout loadout){this.name=name;this.round=round;this.stats=stats==null?null:stats.clone();this.loadout=loadout;}
        boolean same(Card other){return name.equals(other.name)&&round==other.round&&Arrays.equals(stats,other.stats)&&
            (loadout==null?other.loadout==null:loadout.same(other.loadout));}
    }
    final long session;
    final String phase,context;
    final Card[] cards;
    final Cue cue;
    final int observedRounds;
    BroadcastFrame(long session,String phase,String context,Card[] cards,Cue cue,int observedRounds){
        this.session=session;this.phase=phase;this.context=context;this.cards=cards.clone();this.cue=cue;this.observedRounds=observedRounds;
    }
    boolean same(BroadcastFrame o){
        if(o==null||session!=o.session||!phase.equals(o.phase)||!context.equals(o.context)||observedRounds!=o.observedRounds||
            (cue==null?o.cue!=null:o.cue==null||cue.id!=o.cue.id)||cards.length!=o.cards.length)return false;
        for(int i=0;i<cards.length;i++)if(!cards[i].same(o.cards[i]))return false;
        return true;
    }
}
