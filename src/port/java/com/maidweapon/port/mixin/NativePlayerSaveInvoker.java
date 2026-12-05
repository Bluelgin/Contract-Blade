package com.maidweapon.port.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Save just the participating player through vanilla/NeoForge's normal persistence path. */
@Mixin(PlayerList.class)
public interface NativePlayerSaveInvoker {
    @Invoker("save")
    void maidWeaponSavePlayer(ServerPlayer player);
}
