package com.maidweapon.forge.system.interior;

import com.maidweapon.forge.system.contract.ContractCarrierData;

import com.maidweapon.forge.item.MaidInfusion;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** First-entry terrain chooser for one concrete contract interior. */
public final class ContractInteriorSelectionService {
    public static void prompt(ServerPlayer player, ItemStack contract) {
        if (player == null || contract.isEmpty() || !MaidInfusion.isInfused(contract)) return;

        promptThemes(player, "/contractinterior choose ", false);
    }

    static void promptShared(ServerPlayer player) {
        promptThemes(player, "/contractinterior choose_shared ", true);
    }

    private static void promptThemes(ServerPlayer player, String command, boolean shared) {
        player.sendSystemMessage(Component.translatable(
                "maid_weapon.message.interior.choose_theme_title"
        ).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatable(
                shared ? "maid_weapon.message.interior.shared_theme_hint" : "maid_weapon.message.interior.choose_theme_hint"
        ).withStyle(ChatFormatting.GRAY));

        for (ContractInteriorTerrainTheme theme : ContractInteriorTerrainTheme.values()) {
            net.minecraft.network.chat.MutableComponent button = Component.literal("  [ ")
                    .append(theme.title())
                    .append(Component.literal(" ]"))
                    .withStyle(style -> style
                            .withColor(ChatFormatting.AQUA)
                            .withClickEvent(new ClickEvent(
                                    ClickEvent.Action.RUN_COMMAND,
                                    command + theme.id()
                            ))
                            .withHoverEvent(new HoverEvent(
                                    HoverEvent.Action.SHOW_TEXT,
                                    theme.description()
                            )));
            player.sendSystemMessage(button.append(
                    Component.literal("  ").append(
                            theme.description().copy().withStyle(ChatFormatting.DARK_GRAY)
                    )
            ));
        }
    }

    public static boolean chooseAndEnter(ServerPlayer player, String themeId) {
        if (player == null) return false;

        ItemStack contract = ContractInteriorService.contractForSelection(player);
        if (contract.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("maid_weapon.message.interior.need_contract"),
                    true
            );
            return false;
        }
        if (!ContractCarrierData.isOwner(contract, player)) {
            player.displayClientMessage(
                    Component.translatable("maid_weapon.message.not_owner"),
                    true
            );
            return false;
        }

        ContractInteriorTerrainTheme theme =
                ContractInteriorTerrainTheme.byId(themeId).orElse(null);
        if (theme == null) {
            player.displayClientMessage(
                    Component.translatable("maid_weapon.message.interior.theme_unknown"),
                    true
            );
            return false;
        }

        net.minecraft.server.MinecraftServer server = player.getServer();
        if (server == null) return false;

        String bindingId = ContractCarrierData.ensureBindingId(contract);
        ContractInteriorSavedData saved =
                ContractInteriorSavedData.get(server);
        ContractInteriorSavedData.Plot plot = saved.getOrCreate(bindingId);

        if (plot.hasTerrainTheme()) {
            player.displayClientMessage(
                    Component.translatable(
                            "maid_weapon.message.interior.theme_already_chosen",
                            ContractInteriorTerrainTheme.byId(plot.terrainTheme())
                                    .map(ContractInteriorTerrainTheme::title)
                                    .orElse(Component.literal(plot.terrainTheme()))
                    ),
                    true
            );
            return ContractInteriorService.enter(player, contract);
        }

        if (!saved.chooseTerrain(bindingId, theme.id())) {
            return false;
        }

        player.sendSystemMessage(Component.translatable(
                "maid_weapon.message.interior.theme_chosen",
                theme.title()
        ).withStyle(ChatFormatting.GREEN));

        return ContractInteriorService.enter(player, contract);
    }

    public static boolean chooseSharedAndEnter(ServerPlayer player, String themeId) {
        if (player == null || !ContractInteriorService.hasKey(player)
                || !ContractInteriorService.contractForSelection(player).isEmpty()
                || ContractInteriorTerrainTheme.byId(themeId).isEmpty()) return false;
        return SharedInteriorService.enter(player, themeId);
    }

    private ContractInteriorSelectionService() {
    }
}
