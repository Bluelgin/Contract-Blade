package com.maidweapon.port.storage;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

class NativeContractStoreTest {
    private final UUID maid = UUID.randomUUID(), owner = UUID.randomUUID(), binding = UUID.randomUUID();
    private CompoundTag snapshot() {
        CompoundTag s = new CompoundTag();
        s.putUUID("UUID", maid);
        s.putUUID("Owner", owner);
        s.putString("foreign", "retained");
        return s;
    }
    @Test void referenceHasBoundedStreamAndPersistentRoundTrip() {
        var r = new ContractReference(maid, owner, binding, UUID.randomUUID());
        var tag = ContractReference.CODEC.encodeStart(NbtOps.INSTANCE, r).result().orElseThrow();
        assertEquals(r, ContractReference.CODEC.parse(NbtOps.INSTANCE, tag).result().orElseThrow());
        var buf = Unpooled.buffer();
        try {
            ContractReference.STREAM_CODEC.encode(buf, r);
            assertEquals(64, buf.readableBytes());
            assertEquals(r, ContractReference.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally { buf.release(); }
    }
    @Test void snapshotAndPendingStateReloadTogetherAndStaleTicketFails() throws Exception {
        var store = new NativeContractStore();
        store.registerLive(maid, owner, binding);
        var op = UUID.randomUUID();
        var original = snapshot();
        var first = store.beginCapture(maid, owner, binding, op, original);
        original.putString("foreign", "modified");
        var reloaded = NativeContractStore.load(store.save(new CompoundTag(), null), null);
        assertEquals(NativeContractStore.Phase.CAPTURING, reloaded.inspect(maid).phase());
        assertThrows(IllegalStateException.class, () -> reloaded.readStored(first));
        assertThrows(IllegalStateException.class, () -> reloaded.completeCapture(first, UUID.randomUUID()));
        reloaded.completeCapture(first, op);
        var decoded = reloaded.readStored(first);
        assertEquals("retained", decoded.getString("foreign"));
        decoded.remove("foreign");
        assertEquals("retained", reloaded.readStored(first).getString("foreign"));
        UUID manifest = UUID.randomUUID();
        reloaded.beginManifest(first, manifest);
        reloaded.abortManifestWithStoredEvidence(first, manifest);
        assertEquals("retained", reloaded.readStored(first).getString("foreign"));
        reloaded.beginManifest(first, manifest);
        reloaded.completeManifest(first, manifest);
        assertThrows(IllegalStateException.class, () -> reloaded.readStored(first));
        UUID capture2 = UUID.randomUUID();
        var second = reloaded.beginCapture(maid, owner, binding, capture2, snapshot());
        reloaded.completeCapture(second, capture2);
        assertNotEquals(first.ticket(), second.ticket());
        assertThrows(IllegalStateException.class, () -> reloaded.readStored(first));
        assertThrows(IllegalStateException.class, () -> reloaded.readStored(new ContractReference(
            maid, UUID.randomUUID(), binding, second.ticket())));
        assertEquals(snapshot(), reloaded.readStored(second));
    }
    @Test void attentionSurvivesRollbackAndRestartButResetsOnManifest() throws Exception {
        var store = new NativeContractStore();
        store.registerLive(maid, owner, binding);
        var op = UUID.randomUUID();
        var ref = store.beginCapture(maid, owner, binding, op, snapshot());
        store.completeCapture(ref, op);
        assertThrows(IllegalStateException.class, () -> store.markAttentionNotified(ref));
        assertEquals(NativeContractStore.Attention.WAITING, store.advanceAttention(ref, 200, 400));
        var saved = NativeContractStore.load(store.save(new CompoundTag(), null), null);
        assertEquals(NativeContractStore.Attention.DUE, saved.advanceAttention(ref, 200, 400));
        saved.markAttentionNotified(ref);
        saved.beginManifest(ref, op);
        saved.abortManifestWithStoredEvidence(ref, op);
        assertEquals(NativeContractStore.Attention.NOTIFIED, saved.advanceAttention(ref, 200, 400));
        assertEquals(snapshot(), saved.readStored(ref));
        saved.beginManifest(ref, op);
        saved.completeManifest(ref, op);
        var newRef = saved.beginCapture(maid, owner, binding, op, snapshot());
        saved.completeCapture(newRef, op);
        assertThrows(IllegalStateException.class, () -> saved.advanceAttention(ref, 200, 400));
        assertEquals(NativeContractStore.Attention.WAITING, saved.attention(newRef));
    }
    @Test void retainedLiveLeaseSurvivesAbortAndRotatesOnRecall() throws Exception {
        var store=new NativeContractStore();store.registerLive(maid,owner,binding);
        var op=UUID.randomUUID();var first=store.beginCapture(maid,owner,binding,op,snapshot());
        store.completeCapture(first,op);
        var manifest=UUID.randomUUID();store.beginManifest(first,manifest);store.completeManifest(first,manifest,true);
        assertTrue(store.matchesLiveLease(first));
        var retry=UUID.randomUUID();var next=store.beginCapture(maid,owner,binding,retry,snapshot());
        store.abortCaptureWithLiveEvidence(next,retry);
        assertTrue(store.matchesLiveLease(first));
        var again=UUID.randomUUID();var newest=store.beginCapture(maid,owner,binding,again,snapshot());
        store.completeCapture(newest,again);
        assertFalse(store.matchesLiveLease(first));
        assertThrows(IllegalStateException.class,()->store.readStored(first));
        assertEquals(snapshot(),store.readStored(newest));
    }
    @Test void rotationAndManifestAbortKeepSnapshotDetachedAcrossSaveAndReload() throws Exception {
        var store = new NativeContractStore();
        store.registerLive(maid, owner, binding);
        var capture = UUID.randomUUID();
        var input = snapshot();
        var equipment = new CompoundTag();
        equipment.putByteArray("addonPayload", new byte[] {1, 2, 3});
        input.put("equipment", equipment);
        var expected = input.copy();
        var initial = store.beginCapture(maid, owner, binding, capture, input);
        equipment.getByteArray("addonPayload")[0] = 99;
        store.completeCapture(initial, capture);

        var transfer = UUID.randomUUID();
        var rotated = store.beginCarrierTransfer(initial, transfer, proposed -> {
            assertEquals(initial.ticket(), store.inspect(maid).ticket());
            assertNotEquals(initial.ticket(), proposed.ticket());
        });
        assertNotEquals(initial.ticket(), rotated.ticket());
        assertEquals(NativeContractStore.Phase.CAPTURING, store.inspect(maid).phase());
        var disk = store.save(new CompoundTag(), null);
        var loaded = NativeContractStore.load(disk, null);
        disk.getCompound("records").getCompound(maid.toString()).getCompound("snapshot")
            .getCompound("equipment").getByteArray("addonPayload")[1] = 99;
        loaded.completeCapture(rotated, transfer);
        assertThrows(IllegalStateException.class, () -> loaded.readStored(initial));

        var manifest = UUID.randomUUID();
        loaded.beginManifest(rotated, manifest);
        loaded.abortManifestWithStoredEvidence(rotated, manifest);
        var exported = loaded.readStored(rotated);
        assertEquals(expected, exported);
        exported.getCompound("equipment").getByteArray("addonPayload")[2] = 99;
        assertEquals(expected, loaded.readStored(rotated));
    }

    @Test void rotationRejectsInvalidStoredIdentityWithoutChangingLedger() throws Exception {
        var store = new NativeContractStore();
        store.registerLive(maid, owner, binding);
        var capture = UUID.randomUUID();
        var ref = store.beginCapture(maid, owner, binding, capture, snapshot());
        store.completeCapture(ref, capture);
        var disk = store.save(new CompoundTag(), null);
        disk.getCompound("records").getCompound(maid.toString()).getCompound("snapshot")
            .putUUID("Owner", UUID.randomUUID());
        var corrupt = NativeContractStore.load(disk, null);
        assertThrows(java.io.IOException.class, () -> corrupt.beginCarrierTransfer(ref, UUID.randomUUID(), unused -> fail("invalid snapshot reached journal")));
        assertEquals(disk, corrupt.save(new CompoundTag(), null));
    }

    @Test void failedTransferIntentLeavesPriorTicketSnapshotAndPhaseUnchanged() throws Exception {
        var store = new NativeContractStore();
        store.registerLive(maid, owner, binding);
        var capture = UUID.randomUUID();
        var initial = store.beginCapture(maid, owner, binding, capture, snapshot());
        store.completeCapture(initial, capture);
        var before = store.save(new CompoundTag(), null);
        var attempted = UUID.randomUUID();
        assertThrows(java.io.IOException.class, () -> store.beginCarrierTransfer(initial, attempted, proposed -> {
            assertNotEquals(initial.ticket(), proposed.ticket());
            throw new java.io.IOException("cannot persist replacement intent");
        }));
        assertEquals(before, store.save(new CompoundTag(), null));
        assertEquals(snapshot(), store.readStored(initial));
    }

    @Test void photoClaimRequiresOrderedOwnerBoundReceiptAndPersistsOnlyOnce() throws Exception {
        var store=new NativeContractStore();
        store.registerLive(maid,owner,binding);
        var capture=UUID.randomUUID();
        var ref=store.beginCapture(maid,owner,binding,capture,snapshot());
        store.completeCapture(ref,capture);
        store.preparePhoto(ref);
        assertEquals(NativeContractStore.PhotoStage.PREPARED,store.photoClaim(ref).stage());
        assertTrue(store.photoClaims(UUID.randomUUID()).isEmpty());
        assertThrows(IllegalStateException.class,()->store.advancePhoto(ref,NativeContractStore.PhotoStage.PREPARED,
                NativeContractStore.PhotoStage.DELIVERED,-1));
        store.advancePhoto(ref,NativeContractStore.PhotoStage.PREPARED,NativeContractStore.PhotoStage.AVAILABLE,-1);
        var loaded=NativeContractStore.load(store.save(new CompoundTag(),null),null);
        assertEquals(ref,loaded.photoClaims(owner).getFirst().ref());
        loaded.advancePhoto(ref,NativeContractStore.PhotoStage.AVAILABLE,NativeContractStore.PhotoStage.DELIVERING,7);
        assertEquals(7,loaded.photoClaim(ref).slot());
        loaded.advancePhoto(ref,NativeContractStore.PhotoStage.DELIVERING,NativeContractStore.PhotoStage.DELIVERED,-1);
        assertTrue(loaded.photoClaims(owner).isEmpty());
        assertEquals(snapshot(),loaded.readStored(ref));
        var restore=UUID.randomUUID();
        loaded.beginManifest(ref,restore);
        loaded.completeSoulSlabRelease(ref,restore);
        assertNull(loaded.photoClaim(ref));
        assertEquals(ref,loaded.releasedSlabReceipt(maid));
    }

    @Test void specialRecoveryKeepsExactOriginGrantAndConsumesPhotoOnlyOnce() throws Exception{
        for(String id:java.util.List.of("maid_weapon:fox_white","maid_weapon:black_fox")){
            var origin=net.minecraft.resources.ResourceLocation.parse(id);
            var grant=UUID.randomUUID();
            var spirit=NativeContractStore.intrinsicMaid(grant);
            var source=snapshot();source.putUUID("UUID",spirit);
            var op=UUID.randomUUID();var store=new NativeContractStore();
            var ref=store.beginIntrinsic(owner,binding,grant,origin,op,source);
            store.completeCapture(ref,op);store.preparePhoto(ref);
            store.advancePhoto(ref,NativeContractStore.PhotoStage.PREPARED,NativeContractStore.PhotoStage.AVAILABLE,-1);
            store=NativeContractStore.load(store.save(new CompoundTag(),null),null);
            assertEquals(ref,store.photoClaims(owner).getFirst().ref());
            assertTrue(store.photoClaims(UUID.randomUUID()).isEmpty());
            store.advancePhoto(ref,NativeContractStore.PhotoStage.AVAILABLE,NativeContractStore.PhotoStage.DELIVERING,4);
            store.advancePhoto(ref,NativeContractStore.PhotoStage.DELIVERING,NativeContractStore.PhotoStage.DELIVERED,-1);
            assertEquals(source,store.readStored(ref));
            var release=UUID.randomUUID();store.beginManifest(ref,release);
            store.completeRecoveryPhotoRelease(ref,release);
            assertNull(store.photoClaim(ref));assertEquals(ref,store.releasedSlabReceipt(spirit));
            assertTrue(store.originMatches(spirit,java.util.Optional.of(origin)));
            assertFalse(store.originMatches(spirit,java.util.Optional.empty()));
            assertFalse(store.hasLiveLease(spirit));
        }
    }
    @Test void destroyedLiveLeaseRevokesRecallWithoutSnapshotOrClaim() throws Exception{
        var store=new NativeContractStore();store.registerLive(maid,owner,binding);
        var op=UUID.randomUUID();var ref=store.beginCapture(maid,owner,binding,op,snapshot());store.completeCapture(ref,op);
        var manifest=UUID.randomUUID();store.beginManifest(ref,manifest);store.completeManifest(ref,manifest,true);
        store.resident(ref,true);
        assertThrows(IllegalStateException.class,()->store.releaseDestroyedLive(new ContractReference(maid,owner,binding,UUID.randomUUID())));
        store.releaseDestroyedLive(ref);
        var loaded=NativeContractStore.load(store.save(new CompoundTag(),null),null);
        assertFalse(loaded.hasLiveLease(maid));assertFalse(loaded.resident(ref));
        assertEquals(ref,loaded.releasedSlabReceipt(maid));assertTrue(loaded.photoClaims(owner).isEmpty());
        assertThrows(IllegalStateException.class,()->loaded.readStored(ref));
        assertThrows(IllegalStateException.class,()->loaded.releaseDestroyedLive(ref));
    }

    @Test void unknownSchemaPreservedAndInvalidSnapshotDoesNotMutate() {
        var future = new CompoundTag();
        future.putInt("schema", 99);
        future.putString("unknown", "keep");
        var rejected = NativeContractStore.load(future, null);
        assertThrows(IllegalStateException.class, () -> rejected.registerLive(maid, owner, binding));
        assertEquals(future, rejected.save(new CompoundTag(), null));
        var store = new NativeContractStore();
        store.registerLive(maid, owner, binding);
        assertThrows(java.io.IOException.class, () -> store.beginCapture(maid, owner, binding,
            UUID.randomUUID(), new CompoundTag()));
        assertEquals(NativeContractStore.Phase.LIVE, store.inspect(maid).phase());
    }
    @Test void journalFailureCannotPublishFirstCaptureOrOverwriteExistingLiveAuthority() throws Exception {
        var store = new NativeContractStore();
        var op = UUID.randomUUID();
        NativeContractStore.CaptureIntent denied = ref -> { throw new java.io.IOException("journal denied"); };
        assertThrows(java.io.IOException.class, () -> store.beginNewCapture(maid, owner, binding, op, snapshot(), denied));
        assertNull(store.inspect(maid));
        store.registerLive(maid, owner, binding);
        var old = store.inspect(maid);
        assertThrows(java.io.IOException.class, () -> store.beginCapture(maid, owner, binding, op, snapshot(), denied));
        assertEquals(old, store.inspect(maid));
        var ref = store.beginCapture(maid, owner, binding, op, snapshot(), next -> assertEquals(old, store.inspect(maid)));
        assertEquals(NativeContractStore.Phase.CAPTURING, store.inspect(maid).phase());
        store.completeCapture(ref, op);
        assertEquals(NativeContractStore.Phase.STORED, store.inspect(maid).phase());
    }
}
