package com.maidweapon.port.fox;

import com.maidweapon.port.oath.NativeOathService;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** One authority for fox-specific effects, independent of victory and of the player's mastery level. */
public final class NativeFoxResidency {
    public static ContractReference authorized(ServerPlayer player, ItemStack carrier, ResourceLocation spirit) {
        if (player == null || player.getServer() == null || !player.isAlive() || player.isSpectator()
                || carrier == null || carrier.isEmpty()) return null;
        var server = player.getServer();
        var owner = player.getUUID();
        var ref = NativeChannelService.selected(server, owner, carrier);
        if (ref == null) {
            var live = NativeChannelService.selectedLive(server, owner, carrier);
            ref = NativeChannelService.displayReference(carrier);
            if (live == null || ref == null || !NativeOathService.burning(server, owner, ref.maid(), ref.binding())
                    || !NativeOathService.active(player)) return null;
        }
        return NativeContractStore.get(server).originMatches(ref.maid(), Optional.of(spirit)) ? ref : null;
    }

    private NativeFoxResidency() {}
}
