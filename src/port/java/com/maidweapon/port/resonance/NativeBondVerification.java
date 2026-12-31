package com.maidweapon.port.resonance;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Only the isolated native gameplay command invokes this fixture. */
public final class NativeBondVerification {
    public static void run(ServerPlayer player, ItemStack weapon) {
        var server = player.serverLevel().getServer();
        var owner = player.getUUID();
        float health = player.getHealth();
        int food = player.getFoodData().getFoodLevel();
        var previous = player.getMainHandItem();
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
            NativeBondRecovery.death(player);
            if (NativeResonanceService.currentStored(server, owner, weapon) != 725)
                throw new IllegalStateException("Expected 30 legacy units of death loss");
            player.setHealth(16);
            player.getFoodData().setFoodLevel(14);
            NativeBondRecovery.observe(player);
            player.setHealth(18);
            player.getFoodData().setFoodLevel(16);
            NativeBondRecovery.observe(player);
            NativeBondRecovery.observe(player);
            if (NativeResonanceService.currentStored(server, owner, weapon) != 745)
                throw new IllegalStateException("Expected a single gain from food and healing");
            NativeResonanceService.recoverStored(server, owner, weapon, 130);
        } finally {
            NativeBondRecovery.forget(player);
            player.setHealth(health);
            player.getFoodData().setFoodLevel(food);
            player.setItemInHand(InteractionHand.MAIN_HAND, previous);
        }
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_BOND_PASS: scaled death loss, food and healing on a recovered binding");
    }
    private NativeBondVerification() {}
}
