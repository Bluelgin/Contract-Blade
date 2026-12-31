package com.maidweapon.port.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The normal level.dat writer already held open by the server's locked world session. */
@Mixin(MinecraftServer.class)
public interface NativeLevelStorageAccessor {
    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess maidWeaponLevelStorage();
}
