package com.maidweapon.port.fox.challenge;
import com.maidweapon.port.storage.DurableNbtFile;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

/** Native independent per-player arena allocation. No combat state or item copy here. */
public final class FoxChallengeSavedData extends SavedData{
    private static final Map<MinecraftServer, FoxChallengeSavedData> LOADED = new WeakHashMap<>();
    private static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final String JOURNAL = "maid-weapon-black-fox-arenas.nbt";

    private final Map<UUID,Integer> cells=new HashMap<>();
    private int next;
    private boolean invalid;
    public static FoxChallengeSavedData get(MinecraftServer server){
        if(!server.isSameThread())throw new IllegalStateException("Server thread required");
        synchronized (LOADED) {
            return LOADED.computeIfAbsent(server, FoxChallengeSavedData::readAuthoritative);
        }
    }

    private static Path journal(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(JOURNAL);
    }

    private static FoxChallengeSavedData readAuthoritative(MinecraftServer server) {
        var file = journal(server);
        if (Files.notExists(file)) {
            return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(FoxChallengeSavedData::new,
                    FoxChallengeSavedData::load, null), "maid_weapon_native_fox_challenges");
        }
        try {
            if (Files.size(file) > MAX_BYTES) throw new IOException("Arena journal exceeds limit");
            var result = load(NbtIo.readCompressed(file, NbtAccounter.create(MAX_BYTES)), server.registryAccess());
            if (result.invalid) throw new IOException("Malformed arena journal");
            return result;
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().error("Black Fox arena allocation evidence quarantined", failure);
            var invalid = new FoxChallengeSavedData();
            invalid.invalid = true;
            return invalid;
        }
    }

    /** Before escrow/teleport, confirm the cell cannot be reallocated after a process crash. */
    int durableCell(MinecraftServer server, UUID owner) throws IOException {
        if (!server.isSameThread()) throw new IllegalStateException("Server thread required");
        if (invalid) throw new IOException("Arena allocation quarantined");
        int index = cell(owner);
        try {
            DurableNbtFile.replace(journal(server), save(new CompoundTag(), server.registryAccess()), MAX_BYTES, () -> { });
            return index;
        } catch (IOException | RuntimeException failure) {
            invalid = true;
            throw new IOException("Could not commit Black Fox arena allocation", failure);
        }
    }

    boolean owns(UUID owner, int index) {
        return !invalid && Objects.equals(cells.get(owner), index);
    }
    public int cell(UUID player){
        if(invalid)throw new IllegalStateException("Invalid arena data");
        var old=cells.get(player);if(old!=null)return old;
        if(next>=1_000_000)throw new IllegalStateException("Arena capacity");
        int index=next++;cells.put(player,index);setDirty();return index;
    }
    static FoxChallengeSavedData load(CompoundTag tag,HolderLookup.Provider lookup){
        var d=new FoxChallengeSavedData();
        try{
            if(tag.getInt("schema")!=1)throw new IllegalArgumentException("schema");
            if (!tag.contains("next", Tag.TAG_INT) || !(tag.get("cells") instanceof ListTag list)
                    || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND))
                throw new IllegalArgumentException("Malformed arena cells");
            d.next=tag.getInt("next");if(d.next<0||d.next>1_000_000)throw new IllegalArgumentException("next");
            var used=new HashSet<Integer>();
            for(Tag value:list){
                var e=(CompoundTag)value;int index=e.getInt("index");
                if(!e.contains("index",Tag.TAG_INT)||index<0||index>=d.next||!used.add(index)||d.cells.putIfAbsent(e.getUUID("owner"),index)!=null)throw new IllegalArgumentException("Duplicate cell");
            }
        }catch(RuntimeException invalid){d.invalid=true;d.cells.clear();}
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        if(invalid)throw new IllegalStateException("Refusing to overwrite arena data");
        tag.putInt("schema",1);tag.putInt("next",next);var list=new ListTag();
        cells.forEach((owner,index)->{var e=new CompoundTag();e.putUUID("owner",owner);e.putInt("index",index);list.add(e);});
        tag.put("cells",list);return tag;
    }
}
