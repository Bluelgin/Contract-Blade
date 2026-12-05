package com.maidweapon.port.fox.challenge;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.TamableAnimal;

/** Server authority for the challenger, live scope and reserved original blade. */
final class BlackFoxEncounters{
    private record Session(ServerPlayer player, NativeBlackCombatScope scope, UUID custody) {}
    private static final Map<BlackFoxCombatant,Session> SESSIONS=new IdentityHashMap<>();
    private static final Set<BlackFoxCombatant> DEFEATED=Collections.newSetFromMap(new IdentityHashMap<>());
    static boolean register(BlackFoxCombatant boss, ServerPlayer player, boolean shrineTrial){
        if(get(player)!=null||!boss.challenger().equals(player.getUUID()))return false;
        var scope=NativeBlackCombatScope.open(boss.body(),player,boss.arenaOrigin());
        scope.rangedPolicy(source->boss.combat().parryNative(player,source),source->boss.combat().ranged().held(source));
        UUID custody = shrineTrial ? NativeBlackFoxEscrow.get(player.getServer()).bindTrial(player, boss) : null;
        if (shrineTrial && custody == null) {
            scope.close();
            return false;
        }
        SESSIONS.put(boss, new Session(player, scope, custody));
        boss.combat().showBar(player);
        return true;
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
    static boolean confirmFinalCore(BlackFoxCombatant boss, BlackFoxCoreEntity core, DamageSource source) {
        var session = SESSIONS.get(boss);
        if (session == null || core.isSeal() || core.level() != boss.body().level()
                || !boss.combat().corruption().ownsFinalCore(core) || !authorized(source, boss)) {
            return false;
        }
        // Isolated combat fixtures have no original blade to settle.
        if (session.custody == null) return true;
        var server = session.player.getServer();
        return NativeBlackFoxEscrow.get(server).confirmVictory(server, session.player.getUUID(), session.custody,
                boss.body().getUUID(), core.getUUID());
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
