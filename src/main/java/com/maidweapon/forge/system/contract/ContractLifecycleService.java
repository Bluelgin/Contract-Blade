package com.maidweapon.forge.system.contract;

import com.maidweapon.forge.system.contract.ContractCarrierData;

import com.maidweapon.forge.compat.TouhouLittleMaidCompat;
import com.maidweapon.forge.compat.TouhouLittleMaidHelper;
import com.maidweapon.forge.item.MaidInfusion;
import com.maidweapon.forge.system.deployment.ContractWeaponLocator;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Core contract lifecycle facade shared by every contract carrier and the
 * Contract Table.
 *
 * <p>The Core only decides which contract state transition is requested. TLM
 * serialization/film details remain behind the compat facade.</p>
 */
public final class ContractLifecycleService {
    public enum ToggleResult {
        MANIFESTED,
        RECALLED,
        NOT_CONTRACT,
        NOT_OWNER,
        SUPERSEDED,
        MAID_NOT_FOUND,
        FAILED
    }

    public static boolean capture(
            Player player,
            Entity maid,
            ItemStack contract,
            boolean notifyPlayer
    ) {
        if (player == null || maid == null || contract.isEmpty()
                || !MaidInfusion.isWeapon(contract)
                || !TouhouLittleMaidCompat.isTouhouLittleMaidLoaded()
                || !TouhouLittleMaidCompat.isMaidEntity(maid)
                || !com.maidweapon.forge.api.ContractAuthorization.allows(player, contract)) {
            return false;
        }
        if (ContractCarrierData.hasMaidData(contract)
                && !ContractCarrierData.isOwner(contract, player)) {
            return false;
        }
        ContractAnomalyRecoveryService.begin(contract);
        try { return TouhouLittleMaidHelper.convertMaidToWeapon(player, maid, contract, notifyPlayer); }
        finally { ContractAnomalyRecoveryService.end(contract); }
    }

    public static boolean manifest(
            Player player,
            ItemStack contract,
            boolean notifyPlayer
    ) {
        return manifest(player, contract, notifyPlayer, maid -> {});
    }

    public static boolean manifest(Player player, ItemStack contract, boolean notifyPlayer,
                                   java.util.function.Consumer<Entity> beforeSpawn) {
        if (player == null || contract.isEmpty()
                || (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                    && com.maidweapon.forge.system.interior.ContractInteriorService.isRecoveryVisit(serverPlayer))
                || com.maidweapon.forge.system.oath.OathService.active(player)
                || !MaidInfusion.isInfused(contract)
                || !ContractCarrierData.isOwner(contract, player)
                || ContractCarrierData.isContractSuperseded(contract)
                || !com.maidweapon.forge.api.ContractAuthorization.allows(player, contract)) {
            return false;
        }
        String id = ContractCarrierData.getBoundMaidUUID(contract);
        if (com.maidweapon.forge.system.oath.OathRest.deny(player, id, notifyPlayer)) return false;
        if (!ContractWeaponLocator.mayManifest(player, id)) {
            if (notifyPlayer) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("maid_weapon.recovery.still_away"), true);
            return false;
        }
        ContractAnomalyRecoveryService.begin(contract);
        try { return TouhouLittleMaidHelper.convertWeaponToMaid(player, contract, notifyPlayer, beforeSpawn); }
        finally { ContractAnomalyRecoveryService.end(contract); }
    }

    /**
     * Toggle one concrete contract between stored and manifested authority.
     *
     * <p>Stored/live state is derived from the same contract storage boundary
     * used by the Contract Table. The input item class does not get to invent a
     * second lifecycle.</p>
     */
    public static ToggleResult toggle(Player player, ItemStack contract, boolean notifyPlayer) {
        if (com.maidweapon.forge.system.oath.OathService.active(player)) return ToggleResult.FAILED;
        if (player == null || contract.isEmpty() || !MaidInfusion.isInfused(contract)) {
            return ToggleResult.NOT_CONTRACT;
        }
        if (!ContractCarrierData.isOwner(contract, player)) {
            return ToggleResult.NOT_OWNER;
        }
        if (ContractCarrierData.isContractSuperseded(contract)) {
            return ToggleResult.SUPERSEDED;
        }

        if (MaidInfusion.containsMaid(contract)) {
            return manifest(player, contract, notifyPlayer)
                    ? ToggleResult.MANIFESTED
                    : ToggleResult.FAILED;
        }

        String maidId = ContractCarrierData.getBoundMaidUUID(contract);
        Entity maid = maidId == null || maidId.isEmpty()
                ? null
                : ContractWeaponLocator.findManifestedMaid(player, maidId);
        if (maid == null) {
            return ToggleResult.MAID_NOT_FOUND;
        }

        return capture(player, maid, contract, notifyPlayer)
                ? ToggleResult.RECALLED
                : ToggleResult.FAILED;
    }

    public static boolean infuseFromFilm(
            Player player,
            ItemStack film,
            ItemStack contract
    ) {
        return TouhouLittleMaidHelper.infuseFromFilm(player, film, contract);
    }

    public static ItemStack extractToFilm(
            Player player,
            ItemStack contract,
            ItemStack emptyFilm
    ) {
        return TouhouLittleMaidHelper.extractMaidToFilm(
                player,
                contract,
                emptyFilm
        );
    }

    private ContractLifecycleService() {
    }
}
