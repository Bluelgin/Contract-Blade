package com.maidweapon.port.network;

import com.maidweapon.port.fox.FoxSlashBladeAdmission;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.ContractChannels;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeContractStore;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Disposable presentation-only fixture; no ledger grants, inventory writes or publication. */
public final class NativeFoxScopeVerification {
    public static void verifyClosed(ServerPlayer player) {
        if (FoxSlashBladeAdmission.enabled()) throw new IllegalStateException("Default profile required");
        var white = NativeSlashBladeSupport.newWhite(player.registryAccess());
        var black = NativeSlashBladeSupport.newBlack(player.registryAccess());
        if (white.isEmpty() || black.isEmpty()) throw new IllegalStateException("Native named blades required");
        var ordinary = ContractTooltipSnapshot.describe(player, white, 10, true);
        if (ordinary.kind() != ContractTooltipSnapshot.Kind.ORDINARY)
            throw new IllegalStateException("Ordinary named blade acquired special presentation");
        UUID home = UUID.randomUUID();
        var ref = new ContractReference(NativeContractStore.intrinsicMaid(home),player.getUUID(),UUID.randomUUID(),UUID.randomUUID());
        white.set(PortDataTypes.WHITE_FOX_HOME.get(),home);
        select(white,NativeShrineOffering.WHITE_ID,ref);
        check(ContractTooltipSnapshot.describe(player,white,10,true),ContractTooltipSnapshot.Kind.WHITE);
        white.remove(PortDataTypes.WHITE_FOX_HOME.get());
        check(ContractTooltipSnapshot.describe(player,white,10,true),ContractTooltipSnapshot.Kind.TRANSFERRED_WHITE);
        black.set(PortDataTypes.BLACK_FOX_HOME.get(),home);
        select(black,ResourceLocation.parse("maid_weapon:black_fox"),ref);
        check(ContractTooltipSnapshot.describe(player,black,10,true),ContractTooltipSnapshot.Kind.BLACK);
    }
    private static void select(ItemStack blade, ResourceLocation id, ContractReference ref) {
        blade.set(PortDataTypes.CONTRACT_CHANNELS.get(),new ContractChannels(Optional.empty(),
            List.of(new ContractChannels.Intrinsic(id,ref)),Optional.of(id)));
    }
    private static void check(ContractTooltipSnapshot snap, ContractTooltipSnapshot.Kind expected) {
        if (snap.kind() != expected || snap.active() || !snap.route().isEmpty())
            throw new IllegalStateException("Disabled special route advertised or identity lost: "+expected);
    }
    private NativeFoxScopeVerification() {}
}
