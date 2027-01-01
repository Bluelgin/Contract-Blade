package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.FoxModelPackBootstrap;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.ContractChannels;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.storage.NativeTransferJournal;
import com.maidweapon.port.tlm.NativeIntrinsicSpirits;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Materializes a native contract from the escrow's already committed victory. */
final class BlackFoxVictoryCapture {
    static final ResourceLocation ID = ResourceLocation.parse("maid_weapon:black_fox");
    private static final NativeIntrinsicSpirits.Definition DEFINITION = new NativeIntrinsicSpirits.Definition(
            ID, "黑狐", (player, blade) -> false, maid -> maid.setModelId(FoxModelPackBootstrap.BLACK_MODEL));

    private BlackFoxVictoryCapture() { }

    private static UUID derive(String field, UUID operation) {
        return UUID.nameUUIDFromBytes(("contract-port-black-fox:" + field + ":" + operation)
                .getBytes(StandardCharsets.UTF_8));
    }

    static ContractReference reference(UUID owner, UUID stand, UUID operation) {
        return new ContractReference(NativeContractStore.intrinsicMaid(stand), owner,
                derive("binding", operation), derive("ticket", operation));
    }

    static ItemStack carrier(UUID stand, ContractReference ref, ItemStack original) {
        var blade = original.copy();
        blade.set(PortDataTypes.BLACK_FOX_HOME.get(), stand);
        blade.set(PortDataTypes.CONTRACT_CHANNELS.get(), new ContractChannels(Optional.empty(),
                List.of(new ContractChannels.Intrinsic(ID, ref)), Optional.of(ID)));
        return blade;
    }

    static void ensureStored(ServerLevel level, UUID stand, UUID operation, ContractReference ref, ItemStack blade)
            throws IOException {
        var server = level.getServer();
        if (!FoxModelPackBootstrap.isRegistered(FoxModelPackBootstrap.BLACK_MODEL)) {
            throw new IOException("Original Black Fox model is unavailable");
        }
        for (var world : server.getAllLevels()) {
            if (world.getEntity(ref.maid()) != null) throw new IOException("Intrinsic identity is already live");
        }
        var store = NativeContractStore.get(server);
        var journal = NativeTransferJournal.get(server);
        var snapshot = journal.preparedCapture(ref, operation);
        var view = store.inspect(ref.maid());
        if (snapshot == null) {
            if (view != null) throw new IOException("Intrinsic ledger exists without its issuing journal");
            snapshot = NativeIntrinsicSpirits.snapshot(level, ref.owner(), ref.maid(), ref.binding(), DEFINITION, blade);
            journal.writeIntent(ref, operation, NativeTransferJournal.Kind.CAPTURE, snapshot);
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "victory-capture-intent");
        }
        if (view == null) store.beginIntrinsic(ref, stand, ID, operation, snapshot);
        if (store.matchesIntrinsicCapture(ref, stand, ID, operation, snapshot, NativeContractStore.Phase.CAPTURING)) {
            store.completeCapture(ref, operation);
        }
        store.confirmIntrinsicStored(server, ref, stand, ID, snapshot);
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "victory-ledger-durable");
        journal.confirmPreparedIntrinsic(ref, operation, snapshot);
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) NativeBlackEscrowCrashVerification.boundary(server, "victory-contract-durable");
    }
}
