package com.maidweapon.port.tlm;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.init.ProbeItems;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.ContractChannels;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.Objects;
import com.maidweapon.port.storage.ContractStackDataAccess;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.storage.NativeTransferJournal;
import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/** Native component + server-side snapshot transfer, disposable worlds ONLY. */
public final class PortContractLifecycleTrial {
    private static final Logger LOG = LogUtils.getLogger();

    public static boolean capture(ServerLevel level, EntityMaid live, UUID owner,
                                  String ownerName, ItemStack carrier) {
        return capture(level, live, owner, ownerName, carrier, false, () -> true,null);
    }

    static boolean recaptureReleasedToSlab(ServerLevel level, EntityMaid live, UUID owner,
                                           String ownerName, ItemStack preparedSlab,
                                           java.util.function.BooleanSupplier sourcePresent) {
        return capture(level, live, owner, ownerName, preparedSlab, true, sourcePresent,null);
    }

    private static boolean capture(ServerLevel level, EntityMaid live, UUID owner, String ownerName,
                                   ItemStack carrier, boolean releasedSlab,
                                   java.util.function.BooleanSupplier sourcePresent,ContractReference sharedRef) {
        if (level == null || live == null || owner == null || !level.getServer().isSameThread()) return false;
        if(sharedRef==null&&com.maidweapon.port.interior.NativeSharedInterior.resident(live))return false;
        ContractReference ref = null;
        UUID stagedBinding = null;
        NativeContractStore store = null;
        UUID op = UUID.randomUUID();
        ContractChannels priorChannels = carrier == null ? null : carrier.get(PortDataTypes.CONTRACT_CHANNELS.get());
        ContractChannels writtenChannels = null;
        try {
            if (!sourcePresent.getAsBoolean() || live.level() != level || live.isRemoved() || !live.isAlive()
                    || level.getEntity(live.getUUID()) != live || !owner.equals(live.getOwnerUUID())
                    || !validCaptureCarrier(carrier, releasedSlab) || carrier.has(PortDataTypes.CONTRACT_REFERENCE.get())
                    || ContractStackDataAccess.hasOwnedData(carrier)) return false;
            store = NativeContractStore.get(level.getServer());
            UUID maid = live.getUUID();
            var journal = NativeTransferJournal.get(level.getServer());
            if (!journal.permits(maid) && !com.maidweapon.port.recovery.NativeLiveReconciliation.acknowledgeReleasedSlab(level.getServer(),live)) return false;
            var v = store.inspect(maid);
            // White Fox already supports changing weapons through its seal. Rebinding
            // the actual released entity is equivalent to that transfer; Black Fox
            // remains subject to its original-home escrow policy.
            boolean whiteRebind=priorChannels==null&&!releasedSlab&&v!=null
                    &&store.releasedSlabReceipt(maid)!=null
                    &&store.originMatches(maid,java.util.Optional.of(com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID))
                    &&com.maidweapon.port.item.NativeCarriers.dedicatedBlade(carrier);
            if (releasedSlab && (v == null || priorChannels != null)) return false;
            if (priorChannels != null) {
                if (sharedRef==null?NativeChannelService.recall(level.getServer(),owner,carrier,maid)==null:!maid.equals(sharedRef.maid())||!NativeChannelService.interiorAuthorized(level.getServer(),owner,carrier,sharedRef,true)) return false;
            } else if (store.hasLiveLease(maid)||(v!=null&&!whiteRebind&&!store.originMatches(maid,java.util.Optional.empty()))) return false;
            UUID binding;
            if (v == null) {
                if (live.hasData(PortDataTypes.MAID_BINDING)) return false;
                binding = UUID.randomUUID();
                stagedBinding = binding;
                live.setData(PortDataTypes.MAID_BINDING, binding);
            } else {
                if (v.phase() != NativeContractStore.Phase.LIVE || !owner.equals(v.owner())
                        || !live.hasData(PortDataTypes.MAID_BINDING)
                        || !v.binding().equals(live.getData(PortDataTypes.MAID_BINDING))) return false;
                binding = v.binding();
            }
            if(com.maidweapon.port.oath.NativeOathService.burning(level.getServer(),owner,maid,binding))return false;
            NativeMealLifecycle.prepareForStorage(live);
            if (!com.maidweapon.port.projection.NativeProjectionService.clear(live)) return false;
            // Events receive a staged copy; foreign carrier modifications are not committed by this probe.
            CompoundTag snapshot = TlmNativeTransformBridge.captureSnapshot(live, eventCarrier(carrier,sharedRef));
            if (!sourcePresent.getAsBoolean() || live.isRemoved() || level.getEntity(maid) != live || !owner.equals(live.getOwnerUUID())
                    || !validCaptureCarrier(carrier, releasedSlab)
                    || carrier.has(PortDataTypes.CONTRACT_REFERENCE.get())
                    || ContractStackDataAccess.hasOwnedData(carrier)
                    || !live.hasData(PortDataTypes.MAID_BINDING)
                    || !binding.equals(live.getData(PortDataTypes.MAID_BINDING))
                    || !Objects.equals(priorChannels,carrier.get(PortDataTypes.CONTRACT_CHANNELS.get()))
                    || (priorChannels!=null && (sharedRef==null?NativeChannelService.recall(level.getServer(),owner,carrier,maid)==null:!NativeChannelService.interiorAuthorized(level.getServer(),owner,carrier,sharedRef,true)))) return false;
            if (releasedSlab) NativeSoulSlabService.setPreview(carrier,maid,owner,snapshot);
            NativeContractStore.CaptureIntent write = next -> journal.writeIntent(next, op,
                    NativeTransferJournal.Kind.CAPTURE, snapshot);
            ref = v == null ? store.beginNewCapture(maid, owner, binding, op, snapshot, write)
                    : store.beginCapture(maid, owner, binding, op, snapshot, write);
            if (whiteRebind){
                var white=com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID;
                writtenChannels=new ContractChannels(java.util.Optional.empty(),
                    java.util.List.of(new ContractChannels.Intrinsic(white,ref)),java.util.Optional.of(white));
                carrier.set(PortDataTypes.CONTRACT_CHANNELS.get(),writtenChannels);
            }else if (priorChannels == null) carrier.set(PortDataTypes.CONTRACT_REFERENCE.get(), ref);
            else {
                writtenChannels=sharedRef==null?priorChannels.replaceSelected(ref):priorChannels.select(NativeChannelService.interiorChannels(carrier).stream().filter(c->c.ref().equals(sharedRef)).findFirst().orElseThrow().origin()).replaceSelected(ref).select(priorChannels.selectedIntrinsic());
                carrier.set(PortDataTypes.CONTRACT_CHANNELS.get(),writtenChannels);
            }
            live.discard();
            if (!live.isRemoved()) throw new IllegalStateException("Entity not removed");
            store.completeCapture(ref, op);
            return true;
        } catch (Exception failure) {
            LOG.error("Native capture failed; pending records require evidence", failure);
            if (ref != null && store != null && !live.isRemoved()
                    && level.getEntity(live.getUUID()) == live) {
                try {
                    store.abortCaptureWithLiveEvidence(ref, op);
                    if (ref.equals(carrier.get(PortDataTypes.CONTRACT_REFERENCE.get())))
                        carrier.remove(PortDataTypes.CONTRACT_REFERENCE.get());
                    if (writtenChannels!=null && writtenChannels.equals(carrier.get(PortDataTypes.CONTRACT_CHANNELS.get()))){
                        if(priorChannels==null)carrier.remove(PortDataTypes.CONTRACT_CHANNELS.get());
                        else carrier.set(PortDataTypes.CONTRACT_CHANNELS.get(),priorChannels);
                    }
                } catch (RuntimeException unresolved) {
                    LOG.error("Native capture rollback unresolved", unresolved);
                }
            }
            return false;
        } finally {
            // No ledger was published: undo only the attachment this attempt added.
            if (ref == null && stagedBinding != null && !live.isRemoved()
                    && live.hasData(PortDataTypes.MAID_BINDING)
                    && stagedBinding.equals(live.getData(PortDataTypes.MAID_BINDING))) {
                live.removeData(PortDataTypes.MAID_BINDING);
            }
        }
    }

    public static EntityMaid manifest(ServerLevel level, BlockPos destination, UUID owner, ItemStack carrier) {
        return destination==null?null:manifest(level,net.minecraft.world.phys.Vec3.atBottomCenterOf(destination),owner,carrier,maid->{});
    }
    public static EntityMaid manifest(ServerLevel level, net.minecraft.world.phys.Vec3 destination, UUID owner, ItemStack carrier,
                                      java.util.function.Consumer<EntityMaid> beforeSpawn) {
        return manifest(level,destination,owner,carrier,beforeSpawn,null,()->true);
    }
    public static boolean captureShared(ServerLevel level,EntityMaid maid,UUID owner,String name,ItemStack carrier,ContractReference ref,java.util.function.BooleanSupplier present){
        if(!com.maidweapon.port.interior.NativeSharedInterior.authorizes(level.getServer(),ref))return false;
        return capture(level,maid,owner,name,carrier,false,present,ref);
    }
    public static EntityMaid manifestShared(ServerLevel level,net.minecraft.world.phys.Vec3 destination,UUID owner,ItemStack carrier,java.util.function.Consumer<EntityMaid> beforeSpawn,ContractReference ref,java.util.function.BooleanSupplier present){
        if(!com.maidweapon.port.interior.NativeSharedInterior.authorizes(level.getServer(),ref))return null;
        return manifest(level,destination,owner,carrier,beforeSpawn,ref,present);
    }
    private static EntityMaid manifest(ServerLevel level,net.minecraft.world.phys.Vec3 destination,UUID owner,ItemStack carrier,
                                      java.util.function.Consumer<EntityMaid> beforeSpawn,ContractReference sharedRef,java.util.function.BooleanSupplier present){
        if (level == null || destination == null || !Double.isFinite(destination.x) || !Double.isFinite(destination.y)
                || !Double.isFinite(destination.z) || beforeSpawn==null || owner == null || !level.getServer().isSameThread()
                || !validCarrier(carrier)) return null;
        ContractReference ref = null;
        NativeContractStore store = null;
        EntityMaid candidate = null;
        UUID op = UUID.randomUUID();
        boolean began = false;
        boolean publicationAttempted = false;
        try {
            ContractChannels channels = carrier.get(PortDataTypes.CONTRACT_CHANNELS.get());
            ref = sharedRef==null?NativeChannelService.selected(level.getServer(),owner,carrier):NativeChannelService.interiorAuthorized(level.getServer(),owner,carrier,sharedRef,false)?sharedRef:null;
            if (ref == null || !owner.equals(ref.owner())
                    ||(sharedRef==null&&com.maidweapon.port.interior.NativeSharedInterior.reserves(level.getServer(),ref))
                    || com.maidweapon.port.companion.NativeLethalRecall.resting(level.getServer(), ref.maid())
                    || ContractStackDataAccess.hasOwnedData(carrier)) return null;
            var blockPosition=BlockPos.containing(destination);
            if (!level.getWorldBorder().isWithinBounds(blockPosition) || !level.hasChunkAt(blockPosition)) return null;
            for (ServerLevel world : level.getServer().getAllLevels())
                if (world.getEntity(ref.maid()) != null) return null;
            store = NativeContractStore.get(level.getServer());
            var journal = NativeTransferJournal.get(level.getServer());
            if (!journal.permits(ref.maid())) return null;
            CompoundTag snapshot = store.readStored(ref);
            candidate = TlmNativeTransformBridge.prepareManifestCandidate(level, eventCarrier(carrier,sharedRef),
                snapshot, owner, ref.maid());
            if (!candidate.hasData(PortDataTypes.MAID_BINDING)
                    || !ref.binding().equals(candidate.getData(PortDataTypes.MAID_BINDING)))
                throw new IllegalStateException("Native snapshot binding attachment lost or changed");
            candidate.setPos(destination);
            beforeSpawn.accept(candidate);
            if(!ref.maid().equals(candidate.getUUID())||!owner.equals(candidate.getOwnerUUID())
                ||!candidate.hasData(PortDataTypes.MAID_BINDING)||!ref.binding().equals(candidate.getData(PortDataTypes.MAID_BINDING)))
                throw new IllegalStateException("Manifest callback changed identity");
            if (!present.getAsBoolean() || !validCarrier(carrier) || ContractStackDataAccess.hasOwnedData(carrier)
                || !Objects.equals(channels,carrier.get(PortDataTypes.CONTRACT_CHANNELS.get()))
                || (channels==null && !ref.equals(carrier.get(PortDataTypes.CONTRACT_REFERENCE.get())))
                || (channels!=null && carrier.has(PortDataTypes.CONTRACT_REFERENCE.get())) || (sharedRef!=null&&!NativeChannelService.interiorAuthorized(level.getServer(),owner,carrier,sharedRef,false)))
                throw new IllegalStateException("Carrier changed during transform");
            if (!level.noCollision(candidate)) throw new IllegalStateException("Manifestation collision");
            // Ordinary collision/transform validation must not replace a good CAPTURE
            // checkpoint with an unpublishable MANIFEST intent.
            store.beginManifest(ref, op);
            began = true;
            journal.writeIntent(ref, op, NativeTransferJournal.Kind.MANIFEST, snapshot);
            publicationAttempted = true;
            // The entity manager can accept a new entity before its chunk becomes
            // visible to the UUID lookup, e.g. immediately after a dimension change.
            // The add result and NeoForge lifecycle flag establish publication without
            // weakening the journal's fail-closed handling of ambiguous/failed adds.
            if (!level.addFreshEntity(candidate) || !candidate.isAddedToLevel()
                    || candidate.isRemoved() || candidate.level() != level || !ref.maid().equals(candidate.getUUID())
                    || !owner.equals(candidate.getOwnerUUID()) || !candidate.hasData(PortDataTypes.MAID_BINDING)
                    || !ref.binding().equals(candidate.getData(PortDataTypes.MAID_BINDING)))
                throw new IllegalStateException("World publication rejected");
            if(channels==null&&NativeSoulSlabService.recoveryPhoto(carrier))store.completeRecoveryPhotoRelease(ref,op);
            else if (channels==null && NativeSoulSlabService.filled(carrier)) store.completeSoulSlabRelease(ref, op);
            else store.completeManifest(ref, op, channels!=null);
            if (channels==null) carrier.remove(PortDataTypes.CONTRACT_REFERENCE.get());
            return candidate;
        } catch (Exception failure) {
            LOG.warn("Native manifest rejected; snapshot retained unless publication committed", failure);
            // Once publication has been attempted, an exception may hide a partial spawn.
            // Preserve the pending snapshot rather than trusting absence in loaded chunks.
            if (began && !publicationAttempted && ref != null && store != null) {
                boolean absent = true;
                for (ServerLevel world : level.getServer().getAllLevels())
                    if (world.getEntity(ref.maid()) != null) absent = false;
                if (absent) {
                    try { store.abortManifestWithStoredEvidence(ref, op); }
                    catch (RuntimeException unresolved) { LOG.error("Native manifest rollback unresolved", unresolved); }
                }
            }
            return null;
        }
    }

    private static ItemStack eventCarrier(ItemStack carrier,ContractReference ref){
        var copy=carrier.copy();if(ref!=null){var channels=copy.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(channels!=null)copy.set(PortDataTypes.CONTRACT_CHANNELS.get(),channels.select(NativeChannelService.interiorChannels(carrier).stream().filter(c->c.ref().equals(ref)).findFirst().orElseThrow().origin()));}
        return copy;
    }
    private static boolean validCaptureCarrier(ItemStack stack, boolean releasedSlab) {
        return releasedSlab ? NativeSoulSlabService.filled(stack)
            && !stack.has(PortDataTypes.CONTRACT_CHANNELS.get())
            && !com.maidweapon.port.projection.NativeProjection.isCopy(stack) : validCarrier(stack);
    }

    private static boolean validCarrier(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getCount() == 1
                && com.maidweapon.port.item.NativeCarriers.accepts(stack)
                && !(stack.has(PortDataTypes.CONTRACT_CHANNELS.get()) && stack.has(PortDataTypes.CONTRACT_REFERENCE.get()));
    }
    private PortContractLifecycleTrial() {}
}
