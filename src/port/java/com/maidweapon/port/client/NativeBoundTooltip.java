package com.maidweapon.port.client;

import com.maidweapon.port.network.NativeContractTooltipNetwork;
import com.maidweapon.port.network.NativeContractTooltipNetwork.View;
import com.maidweapon.port.storage.ContractReference;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

final class NativeBoundTooltip {
    static void append(List<Component> lines, Player viewer, ContractReference ref) {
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
        var name = view.name().isBlank() ? Component.translatable(
            view.away() && view.favorability() < 0 ? "maid_weapon.native.tip.contract.maid_away" : "entity.touhou_little_maid.maid")
            : Component.literal(view.name());
        var state = Component.translatable(view.away() ? "maid_weapon.tooltip.compact.away" : "maid_weapon.tooltip.compact.stored");
        if (view.level() > 0) add(lines,"maid_weapon.tooltip.compact.identity",view.level(),name,state);
        else add(lines,"maid_weapon.native.tip.contract.identity",name,state);
        if (!Screen.hasShiftDown()) {
            add(lines,"maid_weapon.tooltip.simple.bound.lore");
            lines.add(Component.translatable("maid_weapon.tooltip.simple.shift").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }

        add(lines,"maid_weapon.tooltip.owner",viewer.getGameProfile().getName());
        if (view.favorability() >= 0) add(lines,"maid_weapon.native.tip.contract.favorability",
            view.favorability(),affection(view.favorability()));
        if (view.max() > 0) add(lines,"maid_weapon.native.tip.contract.resonance",view.current(),view.max());
        else add(lines,"maid_weapon.tooltip.resonance.waiting");
        if (view.level() > 0) {
            add(lines,"maid_weapon.native.tip.contract.kills",view.kills());
            add(lines,"maid_weapon.tooltip.unlocked_tier",tier(view.tier()));
            if (view.dragon() > 0 || view.wither() > 0)
                add(lines,"maid_weapon.native.tip.contract.boss_kills",view.dragon(),view.wither());
            add(lines,"maid_weapon.tooltip.next_upgrade",next(view));
        }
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

    private static Component next(View view) {
        String prefix = "maid_weapon.native.tip.contract.upgrade.";
        if (view.ruleKills() > 0) return Component.translatable(prefix+"configured",
            view.ruleTier()<0 ? Component.translatable("maid_weapon.tooltip.upgrade.targets") : tier(view.ruleTier()),
            view.ruleProgress(),view.ruleKills());
        return switch (view.level()) {
            case 10 -> Component.translatable("maid_weapon.tooltip.upgrade.max");
            case 5 -> Component.translatable(prefix+"dragon");
            case 6 -> Component.translatable(prefix+"wither");
            case 7 -> Component.translatable(prefix+"each_three");
            case 8 -> Component.translatable(prefix+"combined",5);
            case 9 -> Component.translatable(prefix+"combined",10);
            default -> Component.translatable(prefix+"tier",view.level());
        };
    }

    private static void add(List<Component> lines,String key,Object...args) {
        lines.add(Component.translatable(key,args).withStyle(ChatFormatting.GRAY));
    }
    private NativeBoundTooltip(){}
}
