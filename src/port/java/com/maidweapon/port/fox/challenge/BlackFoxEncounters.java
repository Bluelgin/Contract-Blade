package com.maidweapon.port.fox.challenge;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.TamableAnimal;

/** Private development encounter authority. Only the disposable test invokes registration until rewards and client are ready. */
final class BlackFoxEncounters{
    private record Session(ServerPlayer player,NativeBlackCombatScope scope){}
    private static final Map<BlackFoxCombatant,Session> SESSIONS=new IdentityHashMap<>();
    private static final Set<BlackFoxCombatant> DEFEATED=Collections.newSetFromMap(new IdentityHashMap<>());
    static boolean register(BlackFoxCombatant boss,ServerPlayer player){
        if(get(player)!=null||!boss.challenger().equals(player.getUUID()))return false;
        var scope=NativeBlackCombatScope.open(boss.body(),player,boss.arenaOrigin());
        scope.rangedPolicy(source->boss.combat().parryNative(player,source),source->boss.combat().ranged().held(source));
        SESSIONS.put(boss,new Session(player,scope));boss.combat().showBar(player);return true;
    }
    static BlackFoxCombatant get(ServerPlayer player){
        for(var e:SESSIONS.entrySet())if(e.getValue().player==player)return e.getKey();
        return null;
    }
    static ServerPlayer player(BlackFoxCombatant boss){var s=SESSIONS.get(boss);return s==null?null:s.player;}
    static boolean registered(BlackFoxCombatant boss){var s=SESSIONS.get(boss);return s!=null&&s.scope.valid();}
    static boolean authorized(DamageSource source,BlackFoxCombatant boss){
        if(!registered(boss)||boss.combat().fight().skill()==BlackFoxFight.Skill.DEFEATED)return false;
        var attacker=source.getEntity();var player=player(boss);
        return attacker!=null&&attacker.level()==boss.body().level()&&(attacker==player
            ||attacker instanceof TamableAnimal maid&&player.getUUID().equals(maid.getOwnerUUID()));
    }
    static void markDefeated(BlackFoxCombatant boss){if(SESSIONS.containsKey(boss))DEFEATED.add(boss);}
    static boolean defeated(BlackFoxCombatant boss){return DEFEATED.contains(boss);}
    static void retire(BlackFoxCombatant boss){
        var s=SESSIONS.remove(boss);DEFEATED.remove(boss);
        try{boss.combat().close();}finally{if(s!=null)s.scope.close();boss.body().discard();}
    }
    static void stop(ServerPlayer p){var boss=get(p);if(boss!=null)retire(boss);}
    static void clear(){for(var boss:List.copyOf(SESSIONS.keySet()))retire(boss);BlackFoxAttackTrace.clear();}
    private BlackFoxEncounters(){}
}
