package com.maidweapon.port.fox.challenge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Render carrier only. The server formation, not this entity, owns all attacks and fees. */
final class BlackFoxSwordCoreVisualEntity extends Entity {
    private static final EntityDataAccessor<Long> BORN = SynchedEntityData.defineId(
            BlackFoxSwordCoreVisualEntity.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(
            BlackFoxSwordCoreVisualEntity.class,EntityDataSerializers.BYTE);

    BlackFoxSwordCoreVisualEntity(EntityType<BlackFoxSwordCoreVisualEntity> type, Level level) {
        super(type,level);
        setNoGravity(true);
        noPhysics = true;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BORN,-1L);
        builder.define(MODE,(byte)0);
    }
    void born(long tick) { entityData.set(BORN,tick); }
    void state(boolean combo,boolean sync) {
        entityData.set(MODE,(byte)((combo ? 1 : 0) | (sync ? 2 : 0)));
    }
    boolean combo() { return (entityData.get(MODE)&1)!=0; }
    boolean sync() { return (entityData.get(MODE)&2)!=0; }
    float age(float partial) {
        long born = entityData.get(BORN);
        return born<0 ? 0 : Math.max(0,level().getGameTime()-born)+partial;
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && (entityData.get(BORN)<0 || age(0)>=BlackFoxSwordCoreTimeline.DURATION))
            discard();
    }
    @Override protected void readAdditionalSaveData(CompoundTag ignored) { }
    @Override protected void addAdditionalSaveData(CompoundTag ignored) { }
}
