package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.domain.resonance.SpiritCosts;
import com.mojang.logging.LogUtils;
import java.util.IdentityHashMap;
import java.util.Map;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;

/** Optional dedicated-server acceptance of the native SlashBlade charge and real projectile hit. */
final class NativeBlackSwordArtVerification {
    private static final class Trial {
        final ServerPlayer owner;
        final Husk target;
        final ItemStack blade;
        final float health;
        final long expires;
        final int paid;
        boolean sawPaidVolley;
        Trial(ServerPlayer owner, Husk target, ItemStack blade, long expires, int paid) {
            this.owner = owner; this.target = target; this.blade = blade;
            this.health = target.getHealth(); this.expires = expires; this.paid = paid;
        }
    }
    private static int cost(SpiritCosts.Action action) {
        return SpiritCosts.scaledPoints(NativeRules.resonance().maximum(), action.basisPoints);
    }
    private static final Map<MinecraftServer, Trial> TRIALS = new IdentityHashMap<>();
    private static final ResourceLocation NONE = ResourceLocation.parse("slashblade:none");

    static void start(ServerPlayer owner, ServerPlayer foreign, ItemStack original, BlockPos anchor) {
        require(Boolean.getBoolean("contractblade.shrineVerify"), "sword-art fixture is isolated");
        var server = owner.getServer();
        if (TRIALS.containsKey(server)) return;
        ItemStack blade = original.copy();
        var access = BladeStateAccess.of(blade).orElseThrow();
        access.setSlashArtsKey(BlackFoxSwordCoreGrowth.ABILITY);
        access.setProudSoulCount(100);
        access.setComboSeq(NONE);
        owner.setItemInHand(InteractionHand.MAIN_HAND, blade);
        var forged = blade.copy();
        foreign.setItemInHand(InteractionHand.MAIN_HAND, forged);
        require(NONE.equals(BladeStateAccess.of(forged).orElseThrow().doChargeAction(foreign, 60))
                && !NativeBlackFoxSwordArt.active(foreign), "foreign exact copy cannot deploy");
        var level = owner.serverLevel();
        double x = (anchor.getX() & ~15) + 7.5, y = anchor.getY() + 55, z = (anchor.getZ() & ~15) + 4.5;
        owner.moveTo(x,y,z,0,0);
        var victim = EntityType.HUSK.create(level);
        require(victim != null, "native target");
        victim.setNoAi(true);
        victim.setNoGravity(true);
        victim.moveTo(x,y,z+9,180,0);
        require(level.addFreshEntity(victim),"publish actual hostile at the native shot position");
        int before = NativeResonanceService.currentStored(server,owner.getUUID(),blade);
        require(before >= 50, "stored native resonance");
        require(NativeBlackFoxSwordArt.DEPLOY.equals(access.doChargeAction(owner,60))
                && NativeBlackFoxSwordArt.active(owner) && access.getProudSoulCount() == 80
                && NativeResonanceService.currentStored(server,owner.getUUID(),blade) == before - cost(SpiritCosts.Action.BLACK_SUMMON),
                "native charge selects and commits once, paying both real pools");
        int paid = NativeResonanceService.currentStored(server,owner.getUUID(),blade);
        require(NONE.equals(access.doChargeAction(owner,60)) && access.getProudSoulCount() == 80
                && paid == NativeResonanceService.currentStored(server,owner.getUUID(),blade),
                "same-tick release cannot double-pay or replace the core");
        TRIALS.put(server,new Trial(owner,victim,blade,level.getGameTime()+95,paid));
    }

    static void tick(ServerTickEvent.Post event) {
        var trial = TRIALS.get(event.getServer());
        if (trial == null) return;
        var p = trial.owner;
        NativeBlackFoxSwordArt.tick(p);
        if (!trial.sawPaidVolley && NativeBlackFoxSwordArt.shots(p) > 0) {
            require(NativeBlackFoxSwordArt.shots(p) > 1
                    && NativeResonanceService.currentStored(p.getServer(),p.getUUID(),trial.blade)
                       == trial.paid - cost(SpiritCosts.Action.BLACK_UPKEEP),
                    "all native shots in one volley share exactly one original upkeep payment");
            trial.sawPaidVolley = true;
        }
        if (trial.target.getHealth() < trial.health) {
            require(trial.sawPaidVolley, "only a paid volley can register the hit");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            NativeBlackFoxSwordArt.tick(p);
            require(!NativeBlackFoxSwordArt.active(p) && NativeBlackFoxSwordArt.shots(p)==0,
                    "loss of original blade cancels active shots");
            trial.target.discard();
            TRIALS.remove(event.getServer());
            LogUtils.getLogger().info("NATIVE_BLACK_SWORD_ART_PASS: native charge, real souls/resonance, hostile projectile hit, foreign denial, cleanup");
        } else if (p.level().getGameTime() >= trial.expires) {
            trial.target.discard();
            NativeBlackFoxSwordArt.clear(p);
            TRIALS.remove(event.getServer());
            LogUtils.getLogger().error("NATIVE_SHRINE_FAIL: paid Black Fox charge did not damage the native hostile target");
        }
    }
    private NativeBlackSwordArtVerification() { }
}
