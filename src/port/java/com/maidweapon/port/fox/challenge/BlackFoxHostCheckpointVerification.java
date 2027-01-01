package com.maidweapon.port.fox.challenge;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.Commands;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Disposable GUI-host-only fixture. Presence does not open integrated shrine pickup. */
final class BlackFoxHostCheckpointVerification {
    static void register(RegisterCommandsEvent event) {
        if (!(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.hostCheckpointVerify"))) return;
        event.getDispatcher().register(Commands.literal("contractportverifyhostcheckpoint")
                .requires(source -> source.hasPermission(2))
                .executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    var server = player.getServer();
                    // Double opt-in: never run on an ordinary world or an actual dedicated server.
                    if (server.isDedicatedServer() || !server.isSingleplayerOwner(player.getGameProfile())
                            || !server.getWorldData().getLevelName().equals("CB Host Checkpoint Fixture")) return 0;
                    var inventory = player.getInventory();
                    int slot = inventory.getFreeSlot();
                    if (slot < 0) return 0;
                    var marker = new ItemStack(Items.AMETHYST_SHARD,17);
                    marker.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                            net.minecraft.network.chat.Component.literal("Contract Blade host checkpoint"));
                    inventory.setItem(slot,marker);
                    inventory.setChanged();
                    try {
                        BlackFoxPlayerCheckpoint.confirm(player);
                        LogUtils.getLogger().info("NATIVE_BLACK_INTEGRATED_CHECKPOINT_PASS: UUID and slot {} verified in level.dat and playerdata",slot);
                        return 1;
                    } catch (java.io.IOException failure) {
                        inventory.setItem(slot,ItemStack.EMPTY);
                        inventory.setChanged();
                        LogUtils.getLogger().error("NATIVE_BLACK_INTEGRATED_CHECKPOINT_FAIL",failure);
                        return 0;
                    }
                }));
    }

    private BlackFoxHostCheckpointVerification() { }
}
