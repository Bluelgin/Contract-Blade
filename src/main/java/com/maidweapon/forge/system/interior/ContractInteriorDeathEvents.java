package com.maidweapon.forge.system.interior;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Recovery follows the owner, not the contract, house, or shared-house leader. */
@Mod.EventBusSubscriber(modid = "maid_weapon")
public final class ContractInteriorDeathEvents {
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("maidweapon")
                .then(Commands.literal("claim-interior-death").then(Commands.argument("claim", UuidArgument.uuid())
                        .executes(ctx -> ContractInteriorDeathRecovery.claim(ctx.getSource().getPlayerOrException(),
                                UuidArgument.getUuid(ctx, "claim")))))
                .then(Commands.literal("interior-death-claims").executes(ctx -> {
                    ContractInteriorDeathRecovery.remind(ctx.getSource().getPlayerOrException());
                    return 1;
                })));
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void clone(PlayerEvent.Clone event) {
        ContractInteriorDeathRecovery.copy(event.getOriginal(), event.getEntity());
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ContractInteriorDeathRecovery.remind(player);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ContractInteriorDeathRecovery.remind(player);
    }
    private ContractInteriorDeathEvents() {}
}
