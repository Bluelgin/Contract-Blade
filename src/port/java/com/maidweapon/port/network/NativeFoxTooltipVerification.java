package com.maidweapon.port.network;

import com.maidweapon.port.storage.NativeChannelService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Assertions for the opt-in real shrine/escrow fixture; never consulted by normal play. */
public final class NativeFoxTooltipVerification {
    public static void check(ServerPlayer owner, ServerPlayer stranger, ItemStack weapon, ContractTooltipSnapshot.Kind kind,
                             boolean active) {
        var ref = NativeChannelService.displayReference(weapon);
        if (ref == null) throw new IllegalStateException("Missing verified fox carrier");
        var view = NativeContractTooltipNetwork.describe(owner,weapon,ref.ticket());
        boolean guest = kind == ContractTooltipSnapshot.Kind.TRANSFERRED_WHITE;
        if (view == null || view.fox().kind() != kind || view.fox().active() != active
                || view.fox().route().getBoolean("known") == guest
                || (!guest && view.level() < 10 && view.fox().route().getInt("next_level") <= view.level())
                || NativeContractTooltipNetwork.describe(stranger,weapon,ref.ticket()) != null)
            throw new IllegalStateException("Wrong owner-scoped growth preview: " + kind);
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_FOX_TOOLTIP_PASS: {} level={} active={}",kind,view.level(),active);
    }

    private NativeFoxTooltipVerification() { }
}
