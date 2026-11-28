package com.maidweapon.port.fox.challenge;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Native independent per-player arena allocation. No combat state or item copy here. */
public final class FoxChallengeSavedData extends SavedData{
    private final Map<UUID,Integer> cells=new HashMap<>();
    private int next;
    private boolean invalid;
    public static FoxChallengeSavedData get(MinecraftServer server){
        if(!server.isSameThread())throw new IllegalStateException("Server thread required");
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(FoxChallengeSavedData::new,FoxChallengeSavedData::load,null),"maid_weapon_native_fox_challenges");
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
            d.next=tag.getInt("next");if(d.next<0||d.next>1_000_000)throw new IllegalArgumentException("next");
            var used=new HashSet<Integer>();
            for(Tag value:tag.getList("cells",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)value;int index=e.getInt("index");
                if(index<0||index>=d.next||!used.add(index)||d.cells.putIfAbsent(e.getUUID("owner"),index)!=null)throw new IllegalArgumentException("Duplicate cell");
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
