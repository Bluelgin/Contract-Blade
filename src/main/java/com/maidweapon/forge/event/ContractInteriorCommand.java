package com.maidweapon.forge.event;

import com.maidweapon.forge.system.interior.ContractInteriorSelectionService;
import com.maidweapon.forge.system.interior.ContractInteriorDeathRecovery;
import com.maidweapon.forge.system.interior.ContractInteriorService;
import net.minecraft.commands.arguments.UuidArgument;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Player-facing commands used by clickable Contract Interior setup messages. */
@Mod.EventBusSubscriber
public final class ContractInteriorCommand {
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        var choose = Commands.literal("choose");
        for (String theme : new String[]{
                "plains_garden",
                "sakura_garden",
                "bamboo_grove",
                "lake_islet",
                "hill_garden"
        }) {
            choose.then(Commands.literal(theme)
                    .executes(ctx -> ContractInteriorSelectionService.chooseAndEnter(
                            ctx.getSource().getPlayerOrException(),
                            theme
                    ) ? 1 : 0));
        }

        var root = Commands.literal("contractinterior").then(choose)
                .then(Commands.literal("recover")
                        .executes(ctx -> ContractInteriorDeathRecovery.enter(ctx.getSource().getPlayerOrException(), null) ? 1 : 0)
                        .then(Commands.argument("drop", UuidArgument.uuid()).executes(ctx ->
                                ContractInteriorDeathRecovery.enter(ctx.getSource().getPlayerOrException(),
                                        UuidArgument.getUuid(ctx, "drop")) ? 1 : 0)))
                .then(Commands.literal("exit").executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    return ContractInteriorService.isRecoveryVisit(player) && ContractInteriorService.exit(player) ? 1 : 0;
                }));
        com.maidweapon.forge.system.interior.home.ContractHomeCommands.addTo(root);
        dispatcher.register(root);
    }

    private ContractInteriorCommand() {
    }
}
