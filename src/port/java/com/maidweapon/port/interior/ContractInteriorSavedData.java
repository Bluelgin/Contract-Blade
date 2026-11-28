package com.maidweapon.port.interior;

import com.maidweapon.port.interior.home.ContractHomeOfflineState;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** One plot per authoritative binding and owner; never reallocates an occupied index.
 * Sessions contain return coordinates and identity only, not duplicate maid/item snapshots.
 */
public final class ContractInteriorSavedData extends SavedData {
    public static final int CELL_SPACING=1024,CELLS_PER_ROW=4096;
    private static final int MAX_PLOTS=1_000_000;
    private final Map<String,Plot> plots=new HashMap<>();
    private final Map<UUID,CompoundTag> sessions=new HashMap<>();
    private int nextIndex;
    private boolean unsupported;
    public static final class Plot{
        private final int index;
        private final UUID owner,maid;
        private int generatedStage;
        private String terrainTheme="";
        private long terrainSeed;
        private ContractHomeOfflineState home=new ContractHomeOfflineState();
        Plot(int index,UUID owner,UUID maid){this.index=index;this.owner=owner;this.maid=maid;}
        public int index(){return index;}
        public UUID owner(){return owner;}
        public UUID maid(){return maid;}
        public int generatedStage(){return generatedStage;}
        public String terrainTheme(){return terrainTheme;}
        public long terrainSeed(){return terrainSeed;}
        public boolean hasTerrainTheme(){return !terrainTheme.isEmpty();}
        public ContractHomeOfflineState home(){return home;}
    }
    public static ContractInteriorSavedData get(MinecraftServer server){
        if(!server.isSameThread())throw new IllegalStateException("Server thread required");
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(ContractInteriorSavedData::new,ContractInteriorSavedData::load,null),"maid_weapon_native_interiors");
    }
    public Plot find(String binding){return unsupported?null:plots.get(binding);}
    public Plot allocate(UUID binding,UUID owner,UUID maid){
        if(unsupported||binding==null||owner==null||maid==null)return null;
        String id=binding.toString();var existing=plots.get(id);
        if(existing!=null)return existing.owner.equals(owner)&&existing.maid.equals(maid)?existing:null;
        if(nextIndex>=MAX_PLOTS)return null;
        var plot=new Plot(nextIndex++,owner,maid);plots.put(id,plot);setDirty();return plot;
    }
    // Builder is allowed to retrieve only an already-authorized allocated plot.
    public Plot getOrCreate(String binding){var p=find(binding);if(p==null)throw new IllegalStateException("Unallocated plot");return p;}
    public boolean chooseTerrain(String binding,String theme){
        var p=find(binding);if(p==null||p.hasTerrainTheme()||ContractInteriorTerrainTheme.byId(theme).isEmpty())return false;
        p.terrainTheme=theme;p.terrainSeed=java.util.concurrent.ThreadLocalRandom.current().nextLong();setDirty();return true;
    }
    public void markGenerated(String binding,int stage){
        var p=getOrCreate(binding);if(stage>p.generatedStage&&stage<=5){p.generatedStage=stage;setDirty();}
    }
    public static int originX(Plot p){return p.index%CELLS_PER_ROW*CELL_SPACING;}
    public static int originZ(Plot p){return p.index/CELLS_PER_ROW*CELL_SPACING;}
    public CompoundTag session(UUID owner){var s=sessions.get(owner);return s==null?null:s.copy();}
    public void session(UUID owner,CompoundTag value){
        if(unsupported)throw new IllegalStateException("Unsupported interior data");
        if(value==null)sessions.remove(owner);else sessions.put(owner,value.copy());setDirty();
    }
    private static ContractInteriorSavedData load(CompoundTag tag,HolderLookup.Provider lookup){
        var data=new ContractInteriorSavedData();
        if(tag.getInt("schema")!=1){data.unsupported=true;return data;}
        try{
            data.nextIndex=tag.getInt("next_index");
            if(data.nextIndex<0||data.nextIndex>MAX_PLOTS)throw new IllegalArgumentException("Index");
            var used=new HashSet<Integer>();
            for(Tag value:tag.getList("plots",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)value;String binding=e.getUUID("binding").toString();int index=e.getInt("index");
                if(index<0||index>=data.nextIndex||!used.add(index)||data.plots.containsKey(binding))throw new IllegalArgumentException("Duplicate plot");
                var p=new Plot(index,e.getUUID("owner"),e.getUUID("maid"));
                p.generatedStage=e.getInt("stage");p.terrainTheme=e.getString("theme");p.terrainSeed=e.getLong("seed");
                if(p.generatedStage<0||p.generatedStage>5||p.hasTerrainTheme()&&ContractInteriorTerrainTheme.byId(p.terrainTheme).isEmpty()
                    ||p.generatedStage>0&&!p.hasTerrainTheme())throw new IllegalArgumentException("Plot profile");
                p.home=ContractHomeOfflineState.load(e.getCompound("home"));data.plots.put(binding,p);
            }
            for(Tag value:tag.getList("sessions",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)value;UUID owner=e.getUUID("owner");var s=e.getCompound("session");
                var p=data.find(s.getUUID("binding").toString());
                if(p==null||!p.owner.equals(owner)||!p.maid.equals(s.getUUID("maid"))||data.sessions.putIfAbsent(owner,s.copy())!=null)throw new IllegalArgumentException("Invalid session");
            }
        }catch(RuntimeException invalid){data.unsupported=true;data.plots.clear();data.sessions.clear();com.mojang.logging.LogUtils.getLogger().error("Interior data quarantined",invalid);}
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        if(unsupported)throw new IllegalStateException("Refusing to overwrite unreadable interior data");
        tag.putInt("schema",1);tag.putInt("next_index",nextIndex);
        var list=new ListTag();
        plots.forEach((binding,p)->{
            var e=new CompoundTag();e.putUUID("binding",UUID.fromString(binding));e.putUUID("owner",p.owner);e.putUUID("maid",p.maid);
            e.putInt("index",p.index);e.putInt("stage",p.generatedStage);e.putString("theme",p.terrainTheme);e.putLong("seed",p.terrainSeed);e.put("home",p.home.save());list.add(e);
        });tag.put("plots",list);
        var visits=new ListTag();sessions.forEach((owner,s)->{var e=new CompoundTag();e.putUUID("owner",owner);e.put("session",s.copy());visits.add(e);});tag.put("sessions",visits);return tag;
    }
}
