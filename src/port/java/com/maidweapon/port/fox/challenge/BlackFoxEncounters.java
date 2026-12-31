package com.maidweapon.port.fox.challenge;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.TamableAnimal;

/** Server authority for the challenger, live scope and reserved original blade. */
final class BlackFoxEncounters{
    // The boss is intentionally not saved. A cold cell may unload it before the players'
    // view tickets reach its spawn 31 blocks away. Keep only a live trial's arena ticking.
    private static final TicketType<UUID> TRIAL = TicketType.create("maid_weapon:black_fox_trial", UUID::compareTo, 100);
    // Two levels from FULL to ENTITY_TICKING, plus the playable radius around the cell origin.
    private static final int TRIAL_RADIUS = 2 + Math.ceilDiv(FoxChallengeArena.RADIUS, 16);

    private static void holdArena(BlackFoxCombatant boss) {
        var source = ((ServerLevel) boss.body().level()).getChunkSource();
        source.addRegionTicket(TRIAL, new ChunkPos(boss.arenaOrigin()), TRIAL_RADIUS, boss.body().getUUID());
    }

    private static void releaseArena(BlackFoxCombatant boss) {
        var source = ((ServerLevel) boss.body().level()).getChunkSource();
        source.removeRegionTicket(TRIAL, new ChunkPos(boss.arenaOrigin()), TRIAL_RADIUS, boss.body().getUUID());
    }

    /** Called once per second by the challenger, independently of the boss's entity ticks. */
    static boolean maintainTrial(ServerPlayer owner) {
        var boss = get(owner);
        if (boss == null) return false;
        if (boss.body().isRemoved()) {
            retire(boss);
            return false;
        }
        if (SESSIONS.get(boss).custody != null) holdArena(boss);
        return true;
    }

    private record Session(ServerPlayer player, NativeBlackCombatScope scope, UUID custody) {}
    private static final Map<BlackFoxCombatant,Session> SESSIONS=new IdentityHashMap<>();
    private static final Map<BlackFoxCombatant,Set<ServerPlayer>> GUESTS=new IdentityHashMap<>();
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
        try {
            if (custody != null) holdArena(boss);
            boss.combat().showBar(player);
            return true;
        } catch (RuntimeException failure) {
            retire(boss);
            throw failure;
        }
    }
    static BlackFoxCombatant get(ServerPlayer player){
        for(var e:SESSIONS.entrySet())if(e.getValue().player==player)return e.getKey();
        return null;
    }
    static ServerPlayer player(BlackFoxCombatant boss){var s=SESSIONS.get(boss);return s==null?null:s.player;}
    static boolean registered(BlackFoxCombatant boss){var s=SESSIONS.get(boss);return s!=null&&s.scope.valid();}
    static boolean authorized(DamageSource source,BlackFoxCombatant boss){
        if(!registered(boss)||boss.combat().fight().skill()==BlackFoxFight.Skill.DEFEATED)return false;
        var attacker=source.getEntity();
        if (attacker == null || attacker.level() != boss.body().level()
                || !FoxChallengeArena.contains(boss.arenaOrigin(),attacker.getX(),attacker.getY(),attacker.getZ())) return false;
        if (attacker instanceof ServerPlayer player) return member(boss, player);
        return attacker instanceof TamableAnimal maid && members(boss).stream()
                .anyMatch(player -> player.getUUID().equals(maid.getOwnerUUID()) && member(boss, player));
    }
    static boolean member(BlackFoxCombatant boss, ServerPlayer p) {
        return registered(boss) && (player(boss)==p || GUESTS.getOrDefault(boss,Set.of()).contains(p))
                && p.isAlive() && !p.isRemoved() && !p.isCreative() && !p.isSpectator()
                && p.level()==boss.body().level() && FoxChallengeArena.contains(boss.arenaOrigin(),p.getX(),p.getY(),p.getZ());
    }
    static List<ServerPlayer> members(BlackFoxCombatant boss) {
        var owner=player(boss);
        if (owner==null) return List.of();
        var result=new ArrayList<ServerPlayer>();
        result.add(owner); result.addAll(GUESTS.getOrDefault(boss,Set.of())); return result;
    }
    static void addGuests(BlackFoxCombatant boss,Collection<ServerPlayer> guests) {
        GUESTS.put(boss,new LinkedHashSet<>(guests));
        for (var guest:guests) boss.combat().showBar(guest);
        if (!guests.isEmpty()) {
            var attr=boss.body().getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (attr!=null) attr.setBaseValue(Math.min(1024,attr.getBaseValue()*(1+.28*guests.size())));
            boss.body().setHealth(boss.body().getMaxHealth());
        }
    }
    static void removeGuest(ServerPlayer player) {
        for (var item:GUESTS.entrySet()) if (item.getValue().remove(player)) item.getKey().combat().hideBar(player);
    }
    static boolean confirmFinalCore(BlackFoxCombatant boss, BlackFoxCoreEntity core, DamageSource source) {
        var session = SESSIONS.get(boss);
        if (session == null || core.isSeal() || core.level() != boss.body().level()
                || !boss.combat().corruption().ownsFinalCore(core) || !authorized(source, boss)) {
            return false;
        }
        return persistVictory(boss,session,core.getUUID());
    }

    static boolean confirmVoidVictory(BlackFoxBossEntity fox,DamageSource source) {
        var session=SESSIONS.get(fox);
        if(session==null || !fox.voidCombat() || !authorized(source,fox)) return false;
        // The final form reuses the bound actor instead of spawning a separate core.
        return persistVictory(fox,session,fox.getUUID());
    }

    private static boolean persistVictory(BlackFoxCombatant boss,Session session,UUID finalTarget) {
        // Isolated combat fixtures have no original blade to settle.
        if (session.custody == null) return true;
        var server = session.player.getServer();
        if (!NativeBlackFoxEscrow.get(server).confirmVictory(server, session.player.getUUID(), session.custody,
                boss.body().getUUID(), finalTarget)) return false;
        var keepsake=server.getAdvancements().get(net.minecraft.resources.ResourceLocation.parse("maid_weapon:black_fox_witness"));
        if (keepsake != null) for (var guest : GUESTS.getOrDefault(boss, Set.of())) {
            if (member(boss, guest)) guest.getAdvancements().award(keepsake, "with_party");
        }
        return true;
    }

    static void markDefeated(BlackFoxCombatant boss){if(SESSIONS.containsKey(boss))DEFEATED.add(boss);}
    static boolean defeated(BlackFoxCombatant boss){return DEFEATED.contains(boss);}
    static void retire(BlackFoxCombatant boss){
        var s=SESSIONS.remove(boss);DEFEATED.remove(boss);GUESTS.remove(boss);
        try {
            boss.combat().close();
        } finally {
            if (s != null && s.custody != null) releaseArena(boss);
            if (s != null) s.scope.close();
            boss.body().discard();
        }
    }
    static void stop(ServerPlayer p){var boss=get(p);if(boss!=null)retire(boss);}
    static void clear(){for(var boss:List.copyOf(SESSIONS.keySet()))retire(boss);BlackFoxAttackTrace.clear();}
    private BlackFoxEncounters(){}
}
