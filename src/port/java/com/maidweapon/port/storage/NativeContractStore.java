package com.maidweapon.port.storage;

import com.maidweapon.port.tlm.VerifiedTlmSnapshot;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Snapshot and authority live in the same 1.21.1 SavedData record. The
 * carrier stores a reference, not the entity snapshot. setDirty is not a
 * durable commit; transfer callers journal and verify external effects.
 */
public final class NativeContractStore extends SavedData {
    public static final String WORLD_KEY = "maid_weapon_port_native_contracts";
    public static final int SCHEMA = 1;
    public enum Phase { LIVE, CAPTURING, STORED, MANIFESTING }
    public record View(UUID maid, UUID owner, UUID binding, Phase phase, UUID ticket, UUID operation) {}
    private final CompoundTag records;
    private final CompoundTag unsupported;

    public NativeContractStore() { this(new CompoundTag(), null); }
    private NativeContractStore(CompoundTag records, CompoundTag unsupported) {
        this.records = records;
        this.unsupported = unsupported;
    }
    public static NativeContractStore get(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Server thread required");
        return server.overworld().getDataStorage().computeIfAbsent(
            new SavedData.Factory<>(NativeContractStore::new, NativeContractStore::load, null), WORLD_KEY);
    }
    public static NativeContractStore load(CompoundTag root, HolderLookup.Provider lookup) {
        if (!root.contains("schema", Tag.TAG_INT) || root.getInt("schema") != SCHEMA
                || !root.contains("records", Tag.TAG_COMPOUND))
            return new NativeContractStore(new CompoundTag(), root.copy());
        return new NativeContractStore(root.getCompound("records").copy(), null);
    }
    @Override public CompoundTag save(CompoundTag target, HolderLookup.Provider lookup) {
        if (unsupported != null) return unsupported.copy();
        target.putInt("schema", SCHEMA);
        target.put("records", records.copy());
        return target;
    }
    private void writable() {
        if (unsupported != null) throw new IllegalStateException("Unsupported native contract schema");
    }
    private CompoundTag entry(UUID maid) {
        writable();
        String key = Objects.requireNonNull(maid).toString();
        if (!records.contains(key, Tag.TAG_COMPOUND)) throw new IllegalStateException("Missing or malformed contract");
        return records.getCompound(key);
    }
    public View inspect(UUID maid) {
        writable();
        if (!records.contains(maid.toString())) return null;
        CompoundTag e = entry(maid);
        if (!e.hasUUID("owner") || !e.hasUUID("binding")) throw new IllegalStateException("Corrupt identity");
        Phase phase = Phase.valueOf(e.getString("phase"));
        UUID ticket = e.hasUUID("ticket") ? e.getUUID("ticket") : null;
        UUID operation = e.hasUUID("operation") ? e.getUUID("operation") : null;
        boolean pending = phase == Phase.CAPTURING || phase == Phase.MANIFESTING;
        boolean sealed = phase != Phase.LIVE;
        if ((sealed != (ticket != null)) || (pending != (operation != null))
                || (sealed != e.contains("snapshot", Tag.TAG_COMPOUND))
                || (e.contains("ticket") && ticket == null)
                || (e.contains("operation") && operation == null)
                || (!sealed && e.contains("snapshot")))
            throw new IllegalStateException("Corrupt contract transition");
        if (e.contains("live_ticket") && (!e.hasUUID("live_ticket") || (phase != Phase.LIVE && phase != Phase.CAPTURING)))
            throw new IllegalStateException("Invalid live carrier lease");
        if (e.contains("released_ticket") && (!e.hasUUID("released_ticket")
                || e.contains("live_ticket") || (phase != Phase.LIVE && phase != Phase.CAPTURING)))
            throw new IllegalStateException("Invalid released soul slab receipt");
        return new View(maid, e.getUUID("owner"), e.getUUID("binding"), phase, ticket, operation);
    }
    public enum PhotoStage { PREPARED, AVAILABLE, DELIVERING, DELIVERED }
    public record PhotoClaim(ContractReference ref,PhotoStage stage,int slot) {}
    public PhotoClaim photoClaim(ContractReference ref) {
        var v=inspect(ref.maid());
        if(v==null||v.phase()!=Phase.STORED||!v.owner().equals(ref.owner())||!v.binding().equals(ref.binding())
                ||!ref.ticket().equals(v.ticket()))return null;
        var data=entry(ref.maid());
        if(!data.contains("recovery_photo"))return null;
        if(!data.contains("recovery_photo",Tag.TAG_STRING)||!data.contains("recovery_slot",Tag.TAG_INT)
                ||!recognizedOrigin(ref.maid()))throw new IllegalStateException("Invalid recovery photo record");
        var stage=PhotoStage.valueOf(data.getString("recovery_photo"));
        int slot=data.getInt("recovery_slot");
        if((stage==PhotoStage.DELIVERING && (slot<0||slot>=36))
                ||(stage!=PhotoStage.DELIVERING && slot!=-1))throw new IllegalStateException("Invalid recovery slot");
        return new PhotoClaim(ref,stage,slot);
    }
    public java.util.List<PhotoClaim> photoClaims(UUID owner) {
        writable();var result=new java.util.ArrayList<PhotoClaim>();
        for(String key:records.getAllKeys()){
            var data=records.getCompound(key);
            if(!data.contains("recovery_photo")||!data.hasUUID("owner")||!owner.equals(data.getUUID("owner")))continue;
            var view=inspect(UUID.fromString(key));
            if(view==null||view.phase()!=Phase.STORED)continue;
            var claim=photoClaim(new ContractReference(view.maid(),owner,view.binding(),view.ticket()));
            if(claim!=null&&claim.stage()!=PhotoStage.DELIVERED)result.add(claim);
        }
        return java.util.List.copyOf(result);
    }
    public void preparePhoto(ContractReference ref) {
        require(ref,Phase.STORED);
        if(photoClaim(ref)!=null||!recognizedOrigin(ref.maid()))
            throw new IllegalStateException("Not an eligible destroyed carrier");
        putPhoto(ref,PhotoStage.PREPARED,-1);
    }
    public void advancePhoto(ContractReference ref,PhotoStage expected,PhotoStage next,int slot){
        var current=photoClaim(ref);
        if(current==null||current.stage()!=expected||next.ordinal()!=expected.ordinal()+1)
            throw new IllegalStateException("Wrong photo receipt stage");
        if(next==PhotoStage.DELIVERING?(slot<0||slot>=36):slot!=-1)throw new IllegalArgumentException("Invalid delivery slot");
        putPhoto(ref,next,slot);
    }
    public void cancelPreparedPhoto(ContractReference ref) {
        var current=photoClaim(ref);
        if(current==null||current.stage()!=PhotoStage.PREPARED)throw new IllegalStateException("Cannot undo photo receipt");
        var next=copyEntryForTransition(entry(ref.maid()));
        next.remove("recovery_photo");next.remove("recovery_slot");put(ref.maid(),next);
    }
    private void putPhoto(ContractReference ref,PhotoStage stage,int slot){
        var next=copyEntryForTransition(entry(ref.maid()));
        next.putString("recovery_photo",stage.name());next.putInt("recovery_slot",slot);put(ref.maid(),next);
    }
    public void confirmPhoto(MinecraftServer server,PhotoClaim claim) throws IOException {
        if(!server.isSameThread()||get(server)!=this||!claim.equals(photoClaim(claim.ref())))
            throw new IOException("Photo recovery state changed");
        server.overworld().getDataStorage().save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        var directory=server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data");
        var file=directory.resolve(WORLD_KEY+".dat");
        try(var channel=java.nio.channels.FileChannel.open(file,java.nio.file.StandardOpenOption.WRITE)){channel.force(true);}
        DurableNbtFile.confirmDirectory(directory);DurableNbtFile.confirmDirectory(directory.getParent());
        var root=net.minecraft.nbt.NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(128L*1024*1024));
        if(!claim.equals(load(root.getCompound("data"),server.registryAccess()).photoClaim(claim.ref())))
            throw new IOException("Stored photo receipt differs from disk");
    }

    /** Only the retained selected carrier may recall this published entity. */
    public boolean hasLiveLease(UUID maid) {
        View v=inspect(maid);
        return v!=null && v.phase()==Phase.LIVE && entry(maid).hasUUID("live_ticket");
    }
    public boolean matchesLiveLease(ContractReference ref) {
        View v=inspect(ref.maid());
        return v!=null && v.phase()==Phase.LIVE && v.owner().equals(ref.owner()) && v.binding().equals(ref.binding())
            && entry(ref.maid()).hasUUID("live_ticket") && entry(ref.maid()).getUUID("live_ticket").equals(ref.ticket());
    }
    public ContractReference liveReference(UUID maid){
        var view=inspect(maid);
        return view!=null&&view.phase()==Phase.LIVE&&entry(maid).hasUUID("live_ticket")
            ?new ContractReference(maid,view.owner(),view.binding(),entry(maid).getUUID("live_ticket")):null;
    }
    public ContractReference releasedSlabReceipt(UUID maid) {
        var view = inspect(maid);
        return view != null && view.phase() == Phase.LIVE && entry(maid).hasUUID("released_ticket")
            && recognizedOrigin(maid)
            ? new ContractReference(maid, view.owner(), view.binding(), entry(maid).getUUID("released_ticket")) : null;
    }
    /** Small live intent metadata; never copies an entity snapshot on a maintenance tick. */
    public java.util.List<ContractReference> liveLeases(UUID owner) {
        writable();var result=new java.util.ArrayList<ContractReference>();
        for (String key:records.getAllKeys()) {
            UUID maid=UUID.fromString(key);var view=inspect(maid);
            if(view.phase()==Phase.LIVE&&view.owner().equals(owner)&&entry(maid).hasUUID("live_ticket"))
                result.add(new ContractReference(maid,owner,view.binding(),entry(maid).getUUID("live_ticket")));
        }
        return java.util.List.copyOf(result);
    }
    public boolean resident(ContractReference reference){return matchesLiveLease(reference)&&entry(reference.maid()).getBoolean("resident");}
    public void resident(ContractReference reference,boolean value){
        if(!matchesLiveLease(reference))throw new IllegalStateException("Stale companion intent");
        var record=entry(reference.maid());
        if(record.getBoolean("resident")!=value){record.putBoolean("resident",value);setDirty();}
    }
    /** Intrinsic origin lives in the ledger, never inferred from item channel text. */
    public boolean originMatches(UUID maid,java.util.Optional<net.minecraft.resources.ResourceLocation> id){
        if(inspect(maid)==null)return false;
        var e=entry(maid);
        if(!e.contains("origin"))return id.isEmpty()&&!e.contains("grant");
        return e.contains("origin",Tag.TAG_STRING)&&e.hasUUID("grant")&&id.isPresent()
            &&maid.equals(intrinsicMaid(e.getUUID("grant")))
            &&id.get().toString().equals(e.getString("origin"));
    }
    /** Origin is obtained only from the ledger and revalidated against the immutable grant. */
    public java.util.Optional<net.minecraft.resources.ResourceLocation> recoveryOrigin(UUID maid) {
        var e=entry(maid);
        var origin=e.contains("origin")?java.util.Optional.ofNullable(net.minecraft.resources.ResourceLocation.tryParse(e.getString("origin"))):
                java.util.Optional.<net.minecraft.resources.ResourceLocation>empty();
        if(!originMatches(maid,origin))throw new IllegalStateException("Malformed origin");
        return origin;
    }
    private boolean recognizedOrigin(UUID maid) {
        var origin=recoveryOrigin(maid);
        return origin.isEmpty()||origin.get().equals(com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID)
                ||origin.get().equals(net.minecraft.resources.ResourceLocation.parse("maid_weapon:black_fox"));
    }
    /** A confirmed lost carrier revokes its lease only. No entity or snapshot is created. */
    public void releaseDestroyedLive(ContractReference ref) {
        if(!matchesLiveLease(ref)||!recognizedOrigin(ref.maid()))throw new IllegalStateException("Stale live lease");
        var next=copyEntryForTransition(entry(ref.maid()));
        next.remove("live_ticket");next.remove("resident");
        next.putUUID("released_ticket",ref.ticket());
        put(ref.maid(),next);
    }
    public void confirmDestroyedLive(MinecraftServer server,ContractReference ref) throws IOException {
        if(!server.isSameThread()||get(server)!=this||!ref.equals(releasedSlabReceipt(ref.maid())))
            throw new IOException("Live release state changed");
        server.overworld().getDataStorage().save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        var directory=server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data");
        var file=directory.resolve(WORLD_KEY+".dat");
        try(var channel=java.nio.channels.FileChannel.open(file,java.nio.file.StandardOpenOption.WRITE)){channel.force(true);}
        DurableNbtFile.confirmDirectory(directory);DurableNbtFile.confirmDirectory(directory.getParent());
        var root=net.minecraft.nbt.NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(128L*1024*1024));
        if(!ref.equals(load(root.getCompound("data"),server.registryAccess()).releasedSlabReceipt(ref.maid())))
            throw new IOException("Stored live release receipt differs from disk");
    }
    /** Deterministic receipt identity prevents replay of the same server-issued grant. */
    public static UUID intrinsicMaid(UUID grant){
        return UUID.nameUUIDFromBytes(("contract-port-intrinsic:"+grant).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    public ContractReference beginIntrinsic(UUID owner,UUID binding,UUID grant,
        net.minecraft.resources.ResourceLocation origin,UUID operation,CompoundTag snapshot) throws IOException{
        var ref = new ContractReference(intrinsicMaid(grant), owner, binding, UUID.randomUUID());
        beginIntrinsic(ref, grant, origin, operation, snapshot);
        return ref;
    }

    public void beginIntrinsic(ContractReference ref, UUID grant, net.minecraft.resources.ResourceLocation origin,
            UUID operation, CompoundTag snapshot) throws IOException {
        if (!ref.maid().equals(intrinsicMaid(grant)) || origin.toString().length() > 128) {
            throw new IllegalArgumentException("Invalid intrinsic grant");
        }
        if (inspect(ref.maid()) != null) throw new IllegalStateException("Intrinsic grant already consumed");
        VerifiedTlmSnapshot.requireIdentity(snapshot, ref.owner(), ref.maid());
        ContractNbtBoundsGuard.validate(snapshot);
        var entry = new CompoundTag();
        entry.putUUID("owner", ref.owner());
        entry.putUUID("binding", ref.binding());
        entry.putString("origin", origin.toString());
        entry.putUUID("grant", grant);
        entry.putUUID("ticket", ref.ticket());
        entry.putUUID("operation", operation);
        entry.put("snapshot", snapshot.copy());
        entry.putString("phase", Phase.CAPTURING.name());
        put(ref.maid(), entry);
    }

    public boolean matchesIntrinsicCapture(ContractReference ref, UUID grant, net.minecraft.resources.ResourceLocation origin,
            UUID operation, CompoundTag snapshot, Phase phase) {
        var view = inspect(ref.maid());
        return view != null && view.phase() == phase && view.owner().equals(ref.owner())
                && view.binding().equals(ref.binding()) && ref.ticket().equals(view.ticket())
                && Objects.equals(view.operation(), phase == Phase.CAPTURING ? operation : null)
                && originMatches(ref.maid(), java.util.Optional.of(origin))
                && grant.equals(entry(ref.maid()).getUUID("grant"))
                && snapshot.equals(entry(ref.maid()).getCompound("snapshot"));
    }

    /** Confirm the persisted native contract after NeoForge's asynchronous SavedData queue has drained. */
    public void confirmIntrinsicStored(MinecraftServer server, ContractReference ref, UUID grant,
            net.minecraft.resources.ResourceLocation origin, CompoundTag snapshot) throws IOException {
        if (!server.isSameThread() || get(server) != this
                || !matchesIntrinsicCapture(ref, grant, origin, null, snapshot, Phase.STORED)) {
            throw new IOException("Stored intrinsic grant no longer matches its intent");
        }
        server.overworld().getDataStorage().save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        var directory = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data");
        var file = directory.resolve(WORLD_KEY + ".dat");
        try (var channel = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        DurableNbtFile.confirmDirectory(directory);
        DurableNbtFile.confirmDirectory(directory.getParent());
        var disk = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(128L * 1024 * 1024));
        if (!load(disk.getCompound("data"), server.registryAccess())
                .matchesIntrinsicCapture(ref, grant, origin, null, snapshot, Phase.STORED)) {
            throw new IOException("Saved intrinsic grant differs from its intent");
        }
    }
    public void registerLive(UUID maid, UUID owner, UUID binding) {
        if (inspect(maid) != null) throw new IllegalStateException("Duplicate maid");
        CompoundTag e = new CompoundTag();
        e.putUUID("owner", Objects.requireNonNull(owner));
        e.putUUID("binding", Objects.requireNonNull(binding));
        e.putString("phase", Phase.LIVE.name());
        put(maid, e);
    }
    @FunctionalInterface
    public interface CaptureIntent {
        void write(ContractReference ref) throws IOException;
    }

    /** First capture/import publishes no authority until the journal write succeeds. */
    public ContractReference beginNewCapture(UUID maid, UUID owner, UUID binding, UUID operation,
                                              CompoundTag snapshot, CaptureIntent intent) throws IOException {
        if(inspect(maid)!=null)throw new IllegalStateException("Maid already registered");
        VerifiedTlmSnapshot.requireIdentity(snapshot,owner,maid);
        ContractNbtBoundsGuard.validate(snapshot);
        var ticket=UUID.randomUUID();var e=new CompoundTag();
        e.putUUID("owner",owner);e.putUUID("binding",binding);e.putUUID("ticket",ticket);
        e.putUUID("operation",operation);e.putString("phase",Phase.CAPTURING.name());
        e.put("snapshot",snapshot.copy());
        var ref = new ContractReference(maid,owner,binding,ticket);
        intent.write(ref);
        put(maid,e);
        return ref;
    }
    /** Move a sealed ordinary contract to another carrier, invalidating every old copy. */
    public ContractReference beginCarrierTransfer(ContractReference ref,UUID operation,CaptureIntent intent) throws IOException {
        require(ref,Phase.STORED);
        if(!originMatches(ref.maid(),java.util.Optional.empty()))throw new IllegalStateException("Intrinsic origin cannot become a native soul slab");
        return rotateStoredCarrier(ref,operation,intent);
    }
    /** White Fox only; the caller must validate the actual table inputs and journal. */
    public ContractReference beginWhiteFoxTransfer(ContractReference ref,UUID operation,CaptureIntent intent) throws IOException {
        require(ref,Phase.STORED);
        if(!originMatches(ref.maid(),java.util.Optional.of(com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID)))throw new IllegalStateException("Not a White Fox origin");
        return rotateStoredCarrier(ref,operation,intent);
    }
    private ContractReference rotateStoredCarrier(ContractReference ref,UUID operation,CaptureIntent intent) throws IOException {
        // Preserve the original readStored validation, but there is no
        // external caller to give a defensive copy to during ticket rotation.
        CompoundTag current = entry(ref.maid());
        validateStoredSnapshot(ref, current.getCompound("snapshot"));
        CompoundTag next = copyEntryForTransition(current);
        UUID ticket = UUID.randomUUID();
        next.putUUID("ticket", ticket);
        next.putUUID("operation", Objects.requireNonNull(operation));
        next.putString("phase", Phase.CAPTURING.name());
        next.remove("recovery_photo");next.remove("recovery_slot");
        var moved = new ContractReference(ref.maid(), ref.owner(), ref.binding(), ticket);
        // The old carrier remains authoritative until its replacement intent is durable.
        intent.write(moved);
        put(ref.maid(), next);
        return moved;
    }
    /**
     * Transitions only edit record metadata. The store owns the snapshot and
     * never mutates it in place or exposes it: inputs, exported reads and
     * persistence boundaries are all detached. Keep other tags defensive.
     */
    private static CompoundTag copyEntryForTransition(CompoundTag current) {
        CompoundTag next = new CompoundTag();
        for (String key : current.getAllKeys()) {
            Tag value = current.get(key);
            next.put(key, key.equals("snapshot") ? value : value.copy());
        }
        return next;
    }
    private void put(UUID maid, CompoundTag e) {
        records.put(maid.toString(), e);
        setDirty();
    }
    private View require(UUID maid, UUID owner, UUID binding, Phase phase) {
        View v = inspect(maid);
        if (v == null || v.phase != phase || !v.owner.equals(owner) || !v.binding.equals(binding))
            throw new IllegalStateException("Contract identity or phase mismatch");
        return v;
    }
    private View require(ContractReference ref, Phase phase) {
        View v = require(ref.maid(), ref.owner(), ref.binding(), phase);
        if (!ref.ticket().equals(v.ticket)) throw new IllegalStateException("Stale carrier ticket");
        return v;
    }
    public ContractReference beginCapture(UUID maid, UUID owner, UUID binding, UUID operation,
                                          CompoundTag snapshot) throws IOException {
        return beginCapture(maid,owner,binding,operation,snapshot,ref -> {});
    }
    public ContractReference beginCapture(UUID maid, UUID owner, UUID binding, UUID operation,
                                          CompoundTag snapshot, CaptureIntent intent) throws IOException {
        require(maid, owner, binding, Phase.LIVE);
        VerifiedTlmSnapshot.requireIdentity(snapshot, owner, maid);
        ContractNbtBoundsGuard.validate(snapshot);
        UUID ticket = UUID.randomUUID();
        CompoundTag next = entry(maid).copy();
        next.put("snapshot", snapshot.copy());
        next.putUUID("ticket", ticket);
        next.putUUID("operation", Objects.requireNonNull(operation));
        next.putString("phase", Phase.CAPTURING.name());
        var ref = new ContractReference(maid, owner, binding, ticket);
        intent.write(ref);
        put(maid, next);
        return ref;
    }
    public CompoundTag readStored(ContractReference ref) throws IOException {
        require(ref, Phase.STORED);
        CompoundTag snapshot = entry(ref.maid()).getCompound("snapshot");
        validateStoredSnapshot(ref, snapshot);
        return snapshot.copy();
    }
    private static void validateStoredSnapshot(ContractReference ref, CompoundTag snapshot) throws IOException {
        ContractNbtBoundsGuard.validate(snapshot);
        VerifiedTlmSnapshot.requireIdentity(snapshot, ref.owner(), ref.maid());
    }
    // Cosmetic time belongs to a single sealed identity. It never enters the
    // entity snapshot or another mod's weapon components.
    public enum Attention { WAITING, DUE, NOTIFIED }
    public Attention attention(ContractReference ref) {
        require(ref, Phase.STORED);
        var data = entry(ref.maid());
        if (data.getBoolean("attention_notified")) return Attention.NOTIFIED;
        return data.getBoolean("attention_due") ? Attention.DUE : Attention.WAITING;
    }

    public Attention advanceAttention(ContractReference ref, int elapsed, int delay) {
        if (elapsed <= 0 || delay <= 0) throw new IllegalArgumentException("Invalid reminder interval");
        Attention previous = attention(ref);
        if (previous != Attention.WAITING) return previous;
        var data = entry(ref.maid());
        long ticks = Math.max(0, data.getInt("attention_ticks")) + (long) elapsed;
        data.putInt("attention_ticks", (int) Math.min(delay, ticks));
        if (ticks >= delay) data.putBoolean("attention_due", true);
        setDirty();
        return ticks >= delay ? Attention.DUE : Attention.WAITING;
    }

    public void markAttentionNotified(ContractReference ref) {
        if (attention(ref) != Attention.DUE) throw new IllegalStateException("No pending reminder");
        entry(ref.maid()).putBoolean("attention_notified", true);
        setDirty();
    }

    /** Narrow server-owned bauble view. A previously validated native snapshot
     * need not be copied or inflated in full for an accessory capability check. */
    public CompoundTag readStoredBaubles(ContractReference ref) {
        require(ref,Phase.STORED);
        var snapshot=entry(ref.maid()).getCompound("snapshot");
        String key=com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid.MAID_BAUBLE_INVENTORY_TAG;
        if(!snapshot.contains(key,Tag.TAG_COMPOUND))throw new IllegalStateException("Missing native baubles");
        var baubles=snapshot.getCompound(key);
        if(!baubles.contains("Size",Tag.TAG_INT)||baubles.getInt("Size")<0||baubles.getInt("Size")>64)
            throw new IllegalStateException("Malformed bauble inventory");
        return baubles.copy();
    }
    /** Narrow immutable native TLM favorability, never read from a client or carrier. */
    public int readStoredFavorability(ContractReference ref) {
        require(ref,Phase.STORED);
        var snapshot=entry(ref.maid()).getCompound("snapshot");
        if(!snapshot.contains("MaidFavorability",Tag.TAG_INT))return -1;
        return Math.max(0,Math.min(384,snapshot.getInt("MaidFavorability")));
    }
    public String readStoredModelId(ContractReference ref) {
        require(ref, Phase.STORED);
        return entry(ref.maid()).getCompound("snapshot").getString(
                com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid.MODEL_ID_TAG);
    }

    /** Read only the bounded display name, not inventory or entity NBT. */
    public String readStoredDisplayName(ContractReference ref,HolderLookup.Provider lookup) {
        require(ref,Phase.STORED);
        var snapshot=entry(ref.maid()).getCompound("snapshot");
        if(!snapshot.contains("CustomName",Tag.TAG_STRING))return "";
        String raw=snapshot.getString("CustomName");
        if(raw.isEmpty()||raw.length()>2048)return "";
        try{
            var name=net.minecraft.network.chat.Component.Serializer.fromJson(raw,lookup);
            return name==null?"":name.getString();
        }catch(RuntimeException invalid){return "";}
    }
    public void completeCapture(ContractReference ref, UUID op) {
        finish(ref, op, Phase.CAPTURING, Phase.STORED);
    }
    public void abortCaptureWithLiveEvidence(ContractReference ref, UUID op) {
        finish(ref, op, Phase.CAPTURING, Phase.LIVE);
    }
    public void beginManifest(ContractReference ref, UUID op) {
        require(ref, Phase.STORED);
        CompoundTag next = copyEntryForTransition(entry(ref.maid()));
        next.putString("phase", Phase.MANIFESTING.name());
        next.putUUID("operation", Objects.requireNonNull(op));
        put(ref.maid(), next);
    }
    public void completeManifest(ContractReference ref, UUID op) {
        completeManifest(ref, op, false);
    }
    public void completeManifest(ContractReference ref, UUID op, boolean retainCarrierLease) {
        finish(ref, op, Phase.MANIFESTING, Phase.LIVE);
        if (retainCarrierLease) {
            entry(ref.maid()).putUUID("live_ticket",ref.ticket());
            setDirty();
        }
    }
    public void completeSoulSlabRelease(ContractReference ref, UUID op) {
        if (!originMatches(ref.maid(), java.util.Optional.empty()))
            throw new IllegalStateException("Intrinsic spirit cannot be released by a soul slab");
        completeManifest(ref, op, false);
        entry(ref.maid()).putUUID("released_ticket", ref.ticket());
        setDirty();
    }
    /** A one-use recovery photo can release an original intrinsic spirit without changing its origin/grant. */
    public void completeRecoveryPhotoRelease(ContractReference ref,UUID op) {
        require(ref,Phase.MANIFESTING);
        var data=entry(ref.maid());
        if(!recognizedOrigin(ref.maid())||!PhotoStage.DELIVERED.name().equals(data.getString("recovery_photo")))
            throw new IllegalStateException("Not a delivered recovery photo");
        completeManifest(ref,op,false);
        entry(ref.maid()).putUUID("released_ticket",ref.ticket());
        setDirty();
    }
    public void abortManifestWithStoredEvidence(ContractReference ref, UUID op) {
        finish(ref, op, Phase.MANIFESTING, Phase.STORED);
    }
    private void finish(ContractReference ref, UUID op, Phase expected, Phase nextPhase) {
        View v = require(ref, expected);
        if (!Objects.requireNonNull(op).equals(v.operation))
            throw new IllegalStateException("Stale transaction");
        CompoundTag next = copyEntryForTransition(entry(ref.maid()));
        next.putString("phase", nextPhase.name());
        next.remove("operation");
        if (nextPhase == Phase.STORED) { next.remove("live_ticket"); next.remove("released_ticket"); next.remove("resident"); }
        if (nextPhase == Phase.LIVE) {
            next.remove("recovery_photo");next.remove("recovery_slot");
            next.remove("ticket");
            next.remove("snapshot");
            next.remove("attention_ticks");
            next.remove("attention_due");
            next.remove("attention_notified");
        }
        put(ref.maid(), next);
    }
}
