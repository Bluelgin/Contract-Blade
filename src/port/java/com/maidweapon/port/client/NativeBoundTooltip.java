package com.maidweapon.port.client;

import com.maidweapon.port.network.ContractTooltipSnapshot;
import com.maidweapon.port.network.NativeContractTooltipNetwork;
import com.maidweapon.port.network.NativeContractTooltipNetwork.View;
import com.maidweapon.port.storage.ContractReference;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

final class NativeBoundTooltip {
    static void append(List<Component> lines, Player viewer, ContractReference ref, net.minecraft.world.item.ItemStack stack) {
        if (viewer == null) return;
        if (!viewer.getUUID().equals(ref.owner())) {
            add(lines,"maid_weapon.tooltip.borrowed_contract_locked");
            return;
        }
        View view = NativeContractTooltipNetwork.hover(viewer, ref.ticket());
        if (view == null) {
            add(lines,"maid_weapon.native.tip.contract.waiting");
            return;
        }
        var mastery = NativeContractTooltipNetwork.displayMastery(viewer,view);
        var name = view.name().isBlank() ? Component.translatable(
            view.away() && view.favorability() < 0 ? "maid_weapon.native.tip.contract.maid_away" : "entity.touhou_little_maid.maid")
            : Component.literal(view.name());
        if (view.name().isBlank() && !view.model().isEmpty()) {
            var model = net.minecraft.resources.ResourceLocation.parse(view.model());
            String key = "model." + model.toLanguageKey() + ".name";
            if (net.minecraft.client.resources.language.I18n.exists(key)) name = Component.translatable(key);
        }
        // Leave anvil names and third-party carrier names alone.
        if (!lines.isEmpty() && com.maidweapon.port.item.NativeCarriers.dedicatedBlade(stack)
                && !stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                && !stack.has(net.minecraft.core.component.DataComponents.ITEM_NAME)) {
            lines.set(0, name.copy().withStyle(ChatFormatting.LIGHT_PURPLE)
                    .append(Component.literal(" · ").withStyle(ChatFormatting.WHITE))
                    .append(stack.getHoverName().copy().withStyle(ChatFormatting.WHITE)));
        }
        var state = Component.translatable(view.away() ? "maid_weapon.tooltip.compact.away" : "maid_weapon.tooltip.compact.stored");
        if (mastery.level() > 0) add(lines,"maid_weapon.tooltip.compact.identity",mastery.level(),name,state);
        else add(lines,"maid_weapon.native.tip.contract.identity",name,state);
        if (!Screen.hasShiftDown()) {
            add(lines, switch (view.fox().kind()) {
                case WHITE, TRANSFERRED_WHITE -> "maid_weapon.tooltip.lore.white";
                case BLACK -> "maid_weapon.tooltip.lore.black";
                default -> "maid_weapon.tooltip.simple.bound.lore";
            });
            lines.add(Component.translatable("maid_weapon.tooltip.simple.shift").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }

        appendFox(lines, view.fox());
        add(lines,"maid_weapon.tooltip.owner",viewer.getGameProfile().getName());
        if (view.favorability() >= 0) add(lines,"maid_weapon.native.tip.contract.favorability",
            view.favorability(),affection(view.favorability()));
        if (view.max() > 0) add(lines,"maid_weapon.native.tip.contract.resonance",view.current(),view.max());
        else add(lines,"maid_weapon.tooltip.resonance.waiting");
        if (mastery.level() > 0) {
            add(lines,"maid_weapon.native.tip.contract.shared_growth");
            add(lines,"maid_weapon.native.tip.contract.kills",mastery.kills());
            add(lines,"maid_weapon.tooltip.unlocked_tier",tier(mastery.tier()));
            if (mastery.dragon() > 0 || mastery.wither() > 0)
                add(lines,"maid_weapon.native.tip.contract.boss_kills",mastery.dragon(),mastery.wither());
            add(lines,"maid_weapon.tooltip.next_upgrade",mastery.goal().description(mastery.level()));
        }
    }

    static void appendFox(List<Component> lines, ContractTooltipSnapshot fox) {
        if (fox.kind() == ContractTooltipSnapshot.Kind.ORDINARY) return;
        if (fox.kind() == ContractTooltipSnapshot.Kind.TRANSFERRED_WHITE) {
            add(lines, "maid_weapon.fox.tooltip.away");
            return;
        }
        var route = fox.route();
        if (!route.getBoolean("known")) {
            add(lines, "maid_weapon.native.tip.contract.route_unavailable");
            return;
        }
        if (fox.kind() == ContractTooltipSnapshot.Kind.WHITE) WhiteFoxTooltipSection.append(lines, route, true);
        else BlackFoxTooltipSection.append(lines, route, true);
        FoxTooltipProgress.append(lines, route);
        if (fox.active())
            lines.add(Component.translatable("maid_weapon.tooltip.compact.equipped").withStyle(ChatFormatting.DARK_GREEN));
        else add(lines, "maid_weapon.native.tip.contract.route_inactive");
    }

    private static Component affection(int value) {
        int rank = value / 64;
        return switch (rank) {
            case 0 -> affectionTitle("ordinary",ChatFormatting.GRAY);
            case 1 -> affectionTitle("familiar",ChatFormatting.WHITE);
            case 2 -> affectionTitle("close",ChatFormatting.YELLOW);
            case 3 -> affectionTitle("trusted",ChatFormatting.GREEN);
            case 4 -> affectionTitle("kindred",ChatFormatting.AQUA);
            default -> affectionTitle("inseparable",ChatFormatting.LIGHT_PURPLE);
        };
    }

    private static Component affectionTitle(String id, ChatFormatting color) {
        return Component.translatable("maid_weapon.favorability."+id).withStyle(color);
    }

    private static Component tier(int value) {
        return Component.translatable("maid_weapon.tooltip.tier."+ (value==0 ? "none" : value));
    }

    private static void add(List<Component> lines,String key,Object...args) {
        lines.add(Component.translatable(key,args).withStyle(ChatFormatting.GRAY));
    }
    private NativeBoundTooltip(){}
}
