package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.challenge.BlackFoxCombatant;
import com.maidweapon.port.fox.challenge.BlackFoxEncounters;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** Targetable phantom-sword/air-melee objective. It has no AI, loot, inventory or saved state. */
public final class BlackFoxCoreEntity extends Monster {
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> SEAL_SLOT =
            net.minecraft.network.syncher.SynchedEntityData.defineId(BlackFoxCoreEntity.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> OWNER_ID =
            net.minecraft.network.syncher.SynchedEntityData.defineId(BlackFoxCoreEntity.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> TETHER =
            net.minecraft.network.syncher.SynchedEntityData.defineId(BlackFoxCoreEntity.class, net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private BlackFoxCombatant encounter;
    // A diversion is never the old ritual's final core. It has no escrow or victory authority.
    private BlackFoxShadowFight diversion;
    void initializeDiversion(BlackFoxBossEntity owner) {
        initializeTether(owner);
        diversion=owner.shadowFight();
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder); builder.define(SEAL_SLOT, -1); builder.define(OWNER_ID, -1); builder.define(TETHER,false);
    }
    public boolean shadowTether() { return entityData.get(TETHER); }
    void initializeTether(BlackFoxCombatant owner) {
        initialize(owner); entityData.set(OWNER_ID,owner.body().getId()); entityData.set(TETHER,true);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(1); setHealth(1); setGlowingTag(false);
        setCustomName(net.minecraft.network.chat.Component.translatable("maid_weapon.fox.shadow.tether_name"));
    }
    public int sealSlot() { return entityData.get(SEAL_SLOT); }
    public int ownerId() { return entityData.get(OWNER_ID); }
    public boolean isSeal() { return sealSlot() >= 0; }
    public void initializeSeal(BlackFoxCombatant owner, int slot) {
        initialize(owner); entityData.set(SEAL_SLOT, slot); entityData.set(OWNER_ID, owner.body().getId());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(24); setHealth(24);
        setCustomName(net.minecraft.network.chat.Component.translatable("maid_weapon.fox.boss.seal_core"));
    }
    public BlackFoxCoreEntity(EntityType<BlackFoxCoreEntity> type, Level level) {
        super(type, level); setNoGravity(true); setNoAi(true); setGlowingTag(true);
    }
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 60)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }
    public void initialize(BlackFoxCombatant owner) { encounter = owner; setHealth(getMaxHealth()); }
    @Override protected void registerGoals() { }
    @Override public boolean isPickable() { return isAlive(); }
    @Override public boolean hurt(DamageSource source, float damage) {
        if (level().isClientSide || encounter == null || !BlackFoxEncounters.authorized(source, encounter)) return false;
        if (diversion!=null) {
            if (!(damage>0) || !diversion.canCut(this)) return false;
            damage=Math.max(1,damage);
        }
        return super.hurt(source, damage);
    }
    @Override public void die(DamageSource source) {
        if (encounter == null || !BlackFoxEncounters.authorized(source, encounter)) return;
        if (diversion!=null) diversion.cutKnot(this);
        else if (isSeal()) encounter.combat().seals().breakCore(this, sealSlot());
        else encounter.combat().corruption().breakCore(this, source);
        discard();
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && (encounter == null || !BlackFoxEncounters.registered(encounter))) discard();
    }
    @Override public boolean isPushable() { return diversion==null && super.isPushable(); }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
}
