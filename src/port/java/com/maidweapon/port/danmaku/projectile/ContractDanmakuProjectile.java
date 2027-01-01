package com.maidweapon.port.danmaku.projectile;

import com.maidweapon.port.api.danmaku.DanmakuRuntimeApi;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;

/** Native TLM visuals and ordinary damage, but with hit-based volley caps and gentle homing. */
public class ContractDanmakuProjectile extends EntityDanmaku {
    private static final boolean ACCEPTANCE = (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.danmaku.acceptance"));
    private boolean acceptanceHomingLogged;
    private int visualForm;
    public void visualForm(int form) { visualForm = form; }
    public int visualForm() { return visualForm; }
    private UUID volleyId;
    private String contractMaid;
    private UUID homingTarget;
    private int homingTicks;

    public ContractDanmakuProjectile(Level world, LivingEntity owner) {
        super(world, owner);
    }

    public void setVolley(UUID id) { volleyId = id; }
    public void bindContractMaid(String maid) { contractMaid = maid; }

    // If the world saves while a bullet is in flight, missing identity must fail closed.
    @Override protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (contractMaid != null) tag.putString("ContractDanmakuMaid", contractMaid);
    }
    @Override protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        contractMaid = tag.contains("ContractDanmakuMaid")
                ? tag.getString("ContractDanmakuMaid") : null;
    }
    public void seek(UUID target, int ticks) {
        homingTarget = target;
        homingTicks = Math.max(0, Math.min(ticks, 24));
    }

    @Override public void tick() {
        if(!level().isClientSide && (!(getOwner() instanceof net.minecraft.server.level.ServerPlayer owner)
            ||!DanmakuContractBinding.accepts(contractMaid,DanmakuRuntimeApi.authorizedMaid(owner))
            ||owner.level()!=level())){discard();return;}
        if(!level().isClientSide&&tickCount>=120){discard();return;}
        super.tick();
        if (level().isClientSide || isRemoved() || homingTicks-- <= 0
                || homingTarget == null || !(level() instanceof ServerLevel server)) return;
        var found = server.getEntity(homingTarget);
        if (!(found instanceof LivingEntity target) || !target.isAlive()) return;
        var previous = getDeltaMovement();
        double speed = previous.length();
        Vec3 delta = target.getEyePosition().subtract(position());
        if (speed < .08 || delta.lengthSqr() < .0001) return;
        var desired = delta.normalize().scale(speed);
        setDeltaMovement(previous.scale(.83).add(desired.scale(.17)));
        hasImpulse = true;
        if (ACCEPTANCE && !acceptanceHomingLogged) {
            acceptanceHomingLogged = true;
            org.slf4j.LoggerFactory.getLogger("MankaAcceptance").info(
                    "MANKA_HOMING entity={} form={} target={} targetMotion={} before={} after={}",
                    getId(), visualForm, target.getUUID(), target.getDeltaMovement(), previous, getDeltaMovement());
        }
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide) return;
        var shooter = getOwner();
        if (!(shooter instanceof net.minecraft.server.level.ServerPlayer player)
                || !(hit.getEntity() instanceof LivingEntity victim)
                || !safeTarget(player, victim)
                || !DanmakuContractBinding.accepts(contractMaid,
                        DanmakuRuntimeApi.authorizedMaid(player))) {
            discard();
            return;
        }

        long tick = level().getGameTime();
        if (volleyId == null || !DanmakuRuntimeApi.mayHit(victim.getUUID(), tick)) {
            discard();
            return;
        }
        float damage = DanmakuRuntimeApi.claim(volleyId, player.getUUID(), victim.getUUID(), tick);
        if (damage <= 0) { discard(); return; }
        setDamage(damage);
        // This affects only the short duration of our own native projectile hurt()
        // call, never the mob's global hurt state or other mods' incoming attacks.
        DanmakuRuntimeApi.record(victim.getUUID(), tick);
        int existingFrames = DanmakuRuntimeApi.relaxFrames(victim);
        float previousHealth = victim.getHealth() + victim.getAbsorptionAmount();
        try {
            super.onHitEntity(hit);
            if (victim.getHealth() + victim.getAbsorptionAmount() < previousHealth)
                DanmakuRuntimeApi.projectileVisual(player, this, visualForm, true, hit.getLocation());
        } finally {
            DanmakuRuntimeApi.restoreFrames(victim, existingFrames);
        }
    }

    public static boolean safeTarget(Player owner, LivingEntity target) {
        if (target == owner || target instanceof Player || target instanceof EntityMaid
                || owner.isAlliedTo(target) || target.isAlliedTo(owner)) return false;
        if (target instanceof TamableAnimal tame && owner.getUUID().equals(tame.getOwnerUUID())) return false;
        return target.isAlive() && !target.isInvulnerable();
    }
}
