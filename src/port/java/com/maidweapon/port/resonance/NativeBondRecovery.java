package com.maidweapon.port.resonance;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.mastery.NativeCombatCredits;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.ContractReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Forge food, health, paired hits and death changes, in the selected maid's own pool. */
public final class NativeBondRecovery {
    record Vitals(UUID binding, int food, float health) {}
    private static final Map<ServerPlayer, Vitals> VITALS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Pairs> PAIRS = new WeakHashMap<>();
    private record Target(UUID victim, UUID binding) {}
    static final class Pairs {
        private final Map<Target, Long> playerHits = new HashMap<>();
        private final Map<Target, Long> maidHits = new HashMap<>();
        private final Map<UUID, Long> rewards = new HashMap<>();

        boolean record(UUID victim, UUID binding, boolean maid, long now) {
            var target = new Target(victim, binding);
            var own = maid ? maidHits : playerHits;
            if (own.size() >= 512) own.values().removeIf(t -> now - t > 60 || t > now);
            if (own.size() < 512 || own.containsKey(target)) own.put(target, now);
            Long other = (maid ? playerHits : maidHits).get(target);
            if (other == null || now < other || now - other > 60) return false;
            rewards.values().removeIf(t -> now - t >= 20 || t > now);
            return rewards.size() < 512 && rewards.putIfAbsent(binding, now) == null;
        }
    }

    static int scaled(float delta, double multiplier) {
        if (!(delta > 0) || !(multiplier > 0) || !Float.isFinite(delta)) return 0;
        return Math.max(1, (int) Math.floor(delta * multiplier));
    }

    private static ContractReference owned(ServerPlayer player, ItemStack stack) {
        var ref = NativeChannelService.displayReference(stack);
        return ref != null && player.getUUID().equals(ref.owner()) && NativeCarriers.formalWeapon(stack) ? ref : null;
    }

    // Passive observation must never acknowledge or repair an incomplete transfer.
    private static EntityMaid following(ServerPlayer player, ItemStack stack, ContractReference ref) {
        var server = player.serverLevel().getServer();
        if (!ref.equals(NativeChannelService.recall(server, ref.owner(), stack, ref.maid()))) return null;
        return NativeChannelService.findLive(server, ref.owner(), ref);
    }

    static void observe(ServerPlayer player) {
        if (!MaidWeaponConfig.SPEC.isLoaded() || player.isSpectator()) return;
        var stack = player.getMainHandItem();
        var ref = owned(player, stack);
        if (ref == null) {
            stack = player.getOffhandItem();
            ref = owned(player, stack);
        }
        if (ref == null) { VITALS.remove(player); return; }
        var now = new Vitals(ref.binding(), player.getFoodData().getFoodLevel(), player.getHealth());
        var before = VITALS.get(player);
        if (now.equals(before)) return;
        VITALS.put(player, now);
        if (before == null || !before.binding().equals(now.binding())) return;
        float health = now.health() - before.health();
        if (health == 0 && now.food() <= before.food()) return;
        var rules = NativeRules.resonance();
        int foodUnits = rules.legacyUnits(scaled(now.food() - before.food(), MaidWeaponConfig.RESONANCE_FOOD_MULTIPLIER.get()));
        double factor = health > 0 ? MaidWeaponConfig.RESONANCE_HEAL_MULTIPLIER.get()
                                  : MaidWeaponConfig.RESONANCE_OWNER_HURT_MULTIPLIER.get();
        int healthUnits = rules.legacyUnits(scaled(Math.abs(health), factor));
        int amount = (int) Math.min(rules.maximum(), (long) foodUnits + healthUnits);
        if (amount <= 0) return;
        var server = player.serverLevel().getServer();
        var live = following(player, stack, ref);
        if (live == null) NativeResonanceService.recoverStored(server, player.getUUID(), stack, amount);
        else NativeResonanceService.recoverLive(server, player.getUUID(), live, amount);
    }

    public static void damage(Entity attacker, LivingEntity target, NativeCombatCredits.Attack hit) {
        if (!MaidWeaponConfig.SPEC.isLoaded() || MaidWeaponConfig.RESONANCE_COOP_REWARD.get() <= 0) return;
        if (attacker instanceof EntityMaid maid && hit != null && hit.live() == maid) {
            record(hit.owner(), target, hit.ref(), maid, true);
        } else if (attacker instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
            var inventory = player.getInventory();
            var seen = new java.util.HashSet<UUID>();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                var stack = inventory.getItem(slot);
                var ref = owned(player, stack);
                if (ref == null || seen.contains(ref.binding())) continue;
                var live = following(player, stack, ref);
                if (live != null && seen.add(ref.binding())) record(player, target, ref, live, false);
            }
        }
    }

    private static void record(ServerPlayer player, LivingEntity target, ContractReference ref,
                               EntityMaid maid, boolean byMaid) {
        if (NativeCompanionService.resident(maid) || maid.level() != player.level()) return;
        long now = player.level().getGameTime();
        if (PAIRS.computeIfAbsent(player, ignored -> new Pairs()).record(target.getUUID(), ref.binding(), byMaid, now)) {
            NativeResonanceService.recoverLive(player.getServer(), player.getUUID(), maid,
                    NativeRules.resonance().legacyUnits(MaidWeaponConfig.RESONANCE_COOP_REWARD.get()));
        }
    }

    public static void death(ServerPlayer player) {
        var stack = player.getMainHandItem();
        var ref = owned(player, stack);
        if (ref == null || !MaidWeaponConfig.SPEC.isLoaded()) return;
        var server = player.serverLevel().getServer();
        int cost = NativeRules.resonance().legacyUnits(MaidWeaponConfig.RESONANCE_DEATH_PENALTY.get());
        if (cost <= 0 || com.maidweapon.port.oath.NativeOathService.burning(server, ref.owner(), ref.maid(), ref.binding())) return;
        var live = following(player, stack, ref);
        int balance = live == null ? NativeResonanceService.currentStored(server, ref.owner(), stack)
                                   : NativeResonanceService.currentLive(server, ref.owner(), live);
        if (balance <= 0) return;
        var attempt = NativeResonanceService.newAttempt();
        if (live == null) NativeResonanceService.payStored(server, ref.owner(), stack, Math.min(balance, cost), attempt);
        else NativeResonanceService.payLive(server, ref.owner(), live, Math.min(balance, cost), attempt);
    }

    public static void forget(ServerPlayer player) {
        PAIRS.remove(player);
        VITALS.remove(player);
    }

    private NativeBondRecovery() {}
}
