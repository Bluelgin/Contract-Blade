package com.maidweapon.forge.compat.tlm;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDeathEvent;
import com.maidweapon.forge.event.MaidBondCombatHandler;
import com.maidweapon.forge.item.MaidInfusion;
import com.maidweapon.forge.system.contract.*;
import com.maidweapon.forge.system.deployment.*;
import com.maidweapon.forge.system.fox.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import java.util.*;

/** Thin native photo/film adapter. No backup directory reads, consumption ledger or replay transactions. */
public final class ContractMaidRebirthBridge {
    private static final Set<Entity> REJECTED = Collections.newSetFromMap(new IdentityHashMap<>());
    // Identity, not Entity.hashCode(): the native spawn can assign a new entity ID.
    // Cleared on both successful and rejected addEntity, never publish before success.
    private record PendingSoulRelease(UUID owner, UUID maid, String binding, UUID lossClaim, CompoundTag fox) { }
    private static final Map<Entity, PendingSoulRelease> PENDING_SOUL_RELEASE = new IdentityHashMap<>();
    public static boolean rejected(Entity entity) { return REJECTED.remove(entity); }
    public static void clearSession() { REJECTED.clear(); PENDING_SOUL_RELEASE.clear(); }

    /** Called at the end of ServerLevel.addEntity, on both success and failure. */
    public static void nativeSoulFinished(Entity entity, boolean added) {
        var pending = PENDING_SOUL_RELEASE.remove(entity);
        if (!added || pending == null || entity.getServer() == null
                || !pending.maid().equals(entity.getUUID())
                || !(entity instanceof net.minecraft.world.entity.TamableAnimal tamed)
                || !pending.owner().equals(tamed.getOwnerUUID())) return;
        var journal = ContractRecoveryJournal.get(entity.getServer());
        var current = journal.transfer(pending.maid().toString());
        if (!journal.knownSchema()
                || !(pending.lossClaim() == null ? "SEAL".equals(current.getString("Kind"))
                    : "LOSS_FILM".equals(current.getString("Kind")) && current.hasUUID("LossClaim")
                      && pending.lossClaim().equals(current.getUUID("LossClaim")))
                || !current.hasUUID("Owner") || !pending.owner().equals(current.getUUID("Owner"))
                || !pending.binding().equals(current.getString("Binding"))) return;
        if (FoxSpiritState.valid(pending.fox())) {
            entity.getPersistentData().put(FoxSpiritState.ROOT, pending.fox().copy());
            FoxSpiritLedger.get(entity.getServer()).record(pending.fox(), "FREE_MAID");
        }
        journal.destination(pending.maid().toString(), pending.owner(), pending.binding(),
                "FREE_MAID", ContractRecoveryJournal.Presence.PRESENT, pending.fox());
    }
    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, MaidDeathEvent.class, ContractMaidRebirthBridge::death);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, MaidAndItemTransformEvent.ToItem.class, event -> {
            if (!event.getMaid().level().isClientSide && event.getMaid().getServer() != null
                    && event.getMaid().level() instanceof net.minecraft.server.level.ServerLevel level
                    && level.getEntity(event.getMaid().getUUID()) == event.getMaid()) {
                event.getMaid().getPersistentData().putBoolean(ContractMaidKeys.NATIVE_STORAGE_TRANSFER, true);
                ContractRecoveryJournal.get(event.getMaid().getServer()).markMaidAbsent(event.getMaid().getStringUUID());
            }
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, MaidAndItemTransformEvent.ToMaid.class, ContractMaidRebirthBridge::rebirth);
    }
    private static void death(MaidDeathEvent event) {
        var maid = event.getMaid();
        if (maid.level().isClientSide || maid.getServer() == null || maid.getOwnerUUID() == null) return;
        var owner = maid.getServer().getPlayerList().getPlayer(maid.getOwnerUUID());
        if (owner != null && MaidBondCombatHandler.protectContractDeath(owner, maid)
                != MaidBondCombatHandler.DeathProtection.NOT_CONTRACT) event.setCanceled(true);
    }
    private static void rebirth(MaidAndItemTransformEvent.ToMaid event) {
        var maid = event.getMaid(); var data = event.getData();
        if (maid.level().isClientSide || maid.getServer() == null || !data.hasUUID("UUID")) return;
        String id = data.getUUID("UUID").toString();
        var journal = ContractRecoveryJournal.get(maid.getServer());
        boolean collision = journal.isMaidPresent(id);
        var destination = journal.transfer(id);
        // Recovery film now owns a concrete claim. Native historical photos and plain
        // copies cannot silently take that exclusive authority before its release.
        if ("LOSS_FILM".equals(destination.getString("Kind"))
                && (!event.getItem().hasTag()
                    || !event.getItem().getTag().getCompound(SoulTalismanService.EMERGENCY).hasUUID("LossClaim"))) {
            REJECTED.add(maid); return;
        }
        for (var level : maid.getServer().getAllLevels()) if (level.getEntity(data.getUUID("UUID")) != null) collision = true;
        if (collision) { REJECTED.add(maid); return; }
        Player owner = data.hasUUID("Owner") ? maid.getServer().getPlayerList().getPlayer(data.getUUID("Owner")) : null;
        boolean ordinarySoulRelease = SoulTalismanService.transferred(event.getItem());
        if (ordinarySoulRelease) {
            if (owner == null || !SoulTalismanService.nativeReleaseAllowed(owner, event.getItem())) {
                REJECTED.add(maid);
                return;
            }
            PENDING_SOUL_RELEASE.put(maid, new PendingSoulRelease(owner.getUUID(),
                    data.getUUID("UUID"), event.getItem().getTag()
                            .getCompound(SoulTalismanService.RECEIPT).getString("Binding"), null, new CompoundTag()));
            // TLM's native slab restores the maid entity, not Contract Blade's separate
            // weapon progress. Carry that progress on the live maid for a later new contract.
            var progress = event.getItem().getTag().getCompound(ContractMaidKeys.FILM_PROGRESS);
            if (!progress.isEmpty()) {
                var forge = data.getCompound("ForgeData").copy();
                forge.put(ContractMaidKeys.EMERGENCY_FILM_PROGRESS, progress.copy());
                data.put("ForgeData", forge);
            }
        }
        boolean emergency = event.getItem().hasTag() && event.getItem().getTag().contains(SoulTalismanService.EMERGENCY);
        boolean confirmedLoss = false;
        if (emergency) {
            var metadata = event.getItem().getTag().getCompound(SoulTalismanService.EMERGENCY);
            if (!data.hasUUID("Owner") || !metadata.hasUUID("Owner")
                    || !data.getUUID("Owner").equals(metadata.getUUID("Owner"))
                    || !id.equals(metadata.getString("Maid"))) { REJECTED.add(maid); return; }
            confirmedLoss = metadata.contains("LossClaim");
            if (confirmedLoss) {
                var current = journal.transfer(id);
                if (!metadata.hasUUID("LossClaim") || owner == null || !journal.knownSchema()
                        || journal.presence(id) != ContractRecoveryJournal.Presence.ABSENT
                        || !"LOSS_FILM".equals(current.getString("Kind"))
                        || !current.hasUUID("LossClaim") || !metadata.getUUID("LossClaim").equals(current.getUUID("LossClaim"))
                        || !current.hasUUID("Owner") || !owner.getUUID().equals(current.getUUID("Owner"))
                        || !metadata.getString("Binding").equals(current.getString("Binding"))
                        || ContractCarrierLossJournal.deliveryPending(maid.getServer(), owner.getUUID(),
                                metadata.getString("Binding"), metadata.getUUID("LossClaim"))) {
                    REJECTED.add(maid); return;
                }
            }
            // Old emergency films carry the entire snapshot; allow copies but never a second real UUID.
            if (!TlmEntityAdapter.restoreEmergencyExtras(maid, data)) { REJECTED.add(maid); return; }
            if (metadata.contains("Fox")) {
                var fox = metadata.getCompound("Fox");
                var ledger = FoxSpiritLedger.get(maid.getServer());
                if (!FoxSpiritState.valid(fox) || !data.getUUID("Owner").equals(fox.getUUID("OwnerUUID"))
                        || !ledger.owns(fox, "EMERGENCY") && (confirmedLoss || !ledger.owns(fox, "FREE_MAID"))
                        || !ledger.maid(fox).isEmpty() && !id.equals(ledger.maid(fox))) { REJECTED.add(maid); return; }
                data.getCompound("ForgeData").put(FoxSpiritState.ROOT, fox.copy());
                maid.getPersistentData().put(FoxSpiritState.ROOT, fox.copy());
                if (!confirmedLoss) ledger.record(fox, "FREE_MAID");
            }
            if (confirmedLoss) PENDING_SOUL_RELEASE.put(maid, new PendingSoulRelease(
                    owner.getUUID(), data.getUUID("UUID"), metadata.getString("Binding"),
                    metadata.getUUID("LossClaim"), metadata.getCompound("Fox").copy()));
        }
        maid.setUUID(data.getUUID("UUID")); // ItemFilm does not call Entity.load; ItemPhoto subsequently does.
        data.getCompound("ForgeData").remove("MaidWeaponRecoveryRejected");
        data.getCompound("ForgeData").remove(ContractMaidKeys.CORE_STORAGE_TRANSFER);
        data.getCompound("ForgeData").remove(ContractMaidKeys.NATIVE_STORAGE_TRANSFER);
        // A deliberately released ordinary soul is free, even if the inventory still
        // contains an older, empty copy of its previous contract weapon.
        if (owner != null && !ordinarySoulRelease && !confirmedLoss) restoreIdentity(owner, maid, data);
        // A native photo is a historical snapshot. The player explicitly requested its restoration.
        if (owner != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItem().getItem()).getPath().equals("photo"))
            owner.displayClientMessage(net.minecraft.network.chat.Component.translatable("maid_weapon.recovery.historical_snapshot"), false);
    }
    /** Reconnect the original identity when a valid empty carrier is available; never overwrite current storage. */
    public static boolean restoreIdentity(Player owner, Entity maid, CompoundTag data) {
        if (!data.hasUUID("UUID") || !data.hasUUID("Owner") || !owner.getUUID().equals(data.getUUID("Owner"))) return false;
        String id = data.getUUID("UUID").toString();
        if (!ContractWeaponLocator.mayManifest(owner, id)) return false;
        String binding = data.getCompound("ForgeData").getString(ContractMaidKeys.ENTITY_BINDING_ID);
        var carrier = binding.isEmpty() ? ContractWeaponLocator.findBoundWeapon(owner, id)
                : ContractWeaponLocator.findBoundWeaponByBinding(owner, binding);
        if (carrier.isEmpty() || !MaidInfusion.isInfused(carrier) || !ContractCarrierData.isOwner(carrier, owner)
                || ContractCarrierData.isContractSuperseded(carrier) || MaidInfusion.containsMaid(carrier)
                || !id.equals(ContractCarrierData.getBoundMaidUUID(carrier))
                || !com.maidweapon.forge.api.ContractAuthorization.allows(owner, carrier)) return false;
        maid.setUUID(data.getUUID("UUID"));
        var forge = data.getCompound("ForgeData");
        // Native photos load after the event, so update both the load payload and the film entity.
        forge.putString(ContractMaidKeys.ENTITY_BINDING_ID, ContractCarrierData.ensureBindingId(carrier));
        maid.getPersistentData().merge(forge.copy());
        ContractRecoveryJournal.get(owner.getServer()).clearIncident(ContractCarrierData.getBindingId(carrier));
        ContractRecoveryService.clearFailure(carrier); ContractRecoveryService.rememberLocation(carrier, maid);
        return true;
    }
    private ContractMaidRebirthBridge() { }
}
