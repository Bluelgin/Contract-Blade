package com.maidweapon.port.mastery;

import com.maidweapon.port.network.NativeMasteryGoal;
import com.maidweapon.port.domain.mastery.MasteryProgress;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Forge-compatible player status and operator-only level correction. */
public final class NativeMasteryCommands {
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("maidweapon")
                .then(Commands.literal("mastery").executes(ctx -> describe(ctx.getSource())))
                .then(Commands.literal("level").requires(source -> source.hasPermission(2))
                        .executes(ctx -> describe(ctx.getSource()))
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, MasteryProgress.MAX_LEVEL))
                                .executes(ctx -> set(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                        IntegerArgumentType.getInteger(ctx, "level")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> set(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "level")))))));
    }

    private static int describe(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player=source.getPlayerOrException();
        try {
            var mastery=NativeMasteryData.get(source.getServer()).read(player.getUUID());
            source.sendSuccess(() -> Component.translatable("maid_weapon.native.mastery.status", mastery.level(),
                    mastery.totalKills(),mastery.dragonKills(),mastery.witherKills(),next(mastery)), false);
            return 1;
        } catch (IllegalStateException|IllegalArgumentException invalid) {
            source.sendFailure(Component.translatable("maid_weapon.native.mastery.unavailable"));
            return 0;
        }
    }

    private static int set(CommandSourceStack source,ServerPlayer player,int level) {
        if (!source.hasPermission(2)) return 0;
        try {
            NativeMasteryData.get(source.getServer()).setLevel(player.getUUID(),level);
            com.maidweapon.port.network.NativeContractTooltipNetwork.syncMastery(player);
            source.sendSuccess(() -> Component.translatable("maid_weapon.native.mastery.set",player.getDisplayName(),level),true);
            return 1;
        } catch (IllegalStateException|IllegalArgumentException invalid) {
            source.sendFailure(Component.translatable("maid_weapon.native.mastery.unavailable"));
            return 0;
        }
    }

    private static Component next(MasteryProgress mastery) {
        return NativeMasteryGoal.forPlayer(mastery).description(mastery.level());
    }

    private NativeMasteryCommands() {}
}
