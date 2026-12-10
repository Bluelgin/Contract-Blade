package com.maidweapon.port.oath;

import java.util.Map;
import java.util.WeakHashMap;

/** Per oath session, per live target, both hit directions sharing one bonus cooldown. */
final class OathCooperation {
    private static final int WINDOW=60;
    private static final int MAX_INTERVAL=1200;
    private static final int MAX_TARGETS=512;
    private static final long NONE=-1;
    private static final class History {
        long player=NONE,maid=NONE,bonus=NONE;
        boolean expired(long now){
            return !within(player,now,WINDOW)&&!within(maid,now,WINDOW)&&!within(bonus,now,MAX_INTERVAL);
        }
    }
    private final Map<Object,History> hits=new WeakHashMap<>();

    void record(Object target,boolean isMaid,long now){
        var history=hits.get(target);
        if(history==null){
            hits.values().removeIf(h->h.expired(now));
            if(hits.size()>=MAX_TARGETS)return;
            history=new History();
            hits.put(target,history);
        }
        if(isMaid)history.maid=now;
        else history.player=now;
    }
    boolean boosted(Object target,boolean isMaid,long now,int interval){
        var history=hits.get(target);
        if(history==null||!within(isMaid?history.player:history.maid,now,WINDOW)
                ||within(history.bonus,now,interval-1))return false;
        history.bonus=now;
        return true;
    }
    private static boolean within(long tick,long now,int window){
        return tick>=0&&now>=tick&&now-tick<=window;
    }
}
