package com.maidweapon.port.interior;

import com.maidweapon.port.interior.home.ContractHomeOfflineState;
import java.util.*;
import com.maidweapon.port.storage.ContractReference;
import net.minecraft.core.BlockPos;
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
    private final Map<UUID,LinkedHashMap<UUID,Recovery>> recoveries=new HashMap<>();
    /** A witness to one vanilla death drop; never stores its ItemStack or the maid. */
    record Recovery(ContractReference ref, UUID drop, BlockPos at) {
        Recovery {
            Objects.requireNonNull(ref);
            Objects.requireNonNull(drop);
            at=Objects.requireNonNull(at).immutable();
        }
    }
    List<Recovery> recoveries(UUID owner){
        var byBinding=recoveries.get(owner);
        return unsupported||byBinding==null?List.of():List.copyOf(byBinding.sequencedValues().reversed());
    }
    Recovery recovery(UUID owner,UUID binding){
        var byBinding=recoveries.get(owner);
        return unsupported||byBinding==null?null:byBinding.get(binding);
    }
    void removeRecovery(UUID owner,UUID binding){
        var byBinding=recoveries.get(owner);
        if(byBinding==null||byBinding.remove(binding)==null)return;
        if(byBinding.isEmpty())recoveries.remove(owner);
        setDirty();
    }
    void recovery(UUID owner,Recovery recovery){
        if(unsupported)throw new IllegalStateException("Unsupported interior data");
        var ref=recovery.ref();
        var plot=find(ref.binding().toString());
        if(plot==null||!owner.equals(ref.owner())||!owner.equals(plot.owner())
                ||!plot.maid().equals(ref.maid())||!NativeInteriorService.nearPlot(recovery.at(),plot))
            throw new IllegalArgumentException("Death drop does not belong to this plot");
        recoveries.computeIfAbsent(owner,k->new LinkedHashMap<>()).putLast(ref.binding(),recovery);setDirty();
    }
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
    static String sharedKey(UUID owner){return "shared:"+owner;}
    public Plot allocateShared(UUID owner){
        if(unsupported||owner==null)return null;
        var id=sharedKey(owner);var existing=plots.get(id);
        if(existing!=null)return existing;
        if(nextIndex>=MAX_PLOTS)return null;
        var plot=new Plot(nextIndex++,owner,owner);plots.put(id,plot);setDirty();return plot;
    }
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
    static ContractInteriorSavedData load(CompoundTag tag,HolderLookup.Provider lookup){
        var data=new ContractInteriorSavedData();
        if(tag.getInt("schema")!=1&&tag.getInt("schema")!=2){data.unsupported=true;return data;}
        try{
            data.nextIndex=tag.getInt("next_index");
            if(data.nextIndex<0||data.nextIndex>MAX_PLOTS)throw new IllegalArgumentException("Index");
            var used=new HashSet<Integer>();
            for(Tag value:tag.getList("plots",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)value;String binding=e.getBoolean("shared")?sharedKey(e.getUUID("owner")):e.getUUID("binding").toString();int index=e.getInt("index");
                if(index<0||index>=data.nextIndex||!used.add(index)||data.plots.containsKey(binding))throw new IllegalArgumentException("Duplicate plot");
                var p=new Plot(index,e.getUUID("owner"),e.getUUID("maid"));
                p.generatedStage=e.getInt("stage");p.terrainTheme=e.getString("theme");p.terrainSeed=e.getLong("seed");
                if(p.generatedStage<0||p.generatedStage>5||p.hasTerrainTheme()&&ContractInteriorTerrainTheme.byId(p.terrainTheme).isEmpty()
                    ||p.generatedStage>0&&!p.hasTerrainTheme())throw new IllegalArgumentException("Plot profile");
                p.home=ContractHomeOfflineState.load(e.getCompound("home"));data.plots.put(binding,p);
            }
            for(Tag value:tag.getList("sessions",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)value;UUID owner=e.getUUID("owner");var s=e.getCompound("session");
                var shared=s.getBoolean("shared");
                var p=data.find(shared?sharedKey(owner):s.getUUID("binding").toString());
                if(p==null||!p.owner.equals(owner)||(!shared&&!p.maid.equals(s.getUUID("maid")))||(shared&&!NativeSharedInterior.validSession(owner,s))||data.sessions.putIfAbsent(owner,s.copy())!=null)throw new IllegalArgumentException("Invalid session");
            }
        }catch(RuntimeException invalid){data.unsupported=true;data.plots.clear();data.sessions.clear();com.mojang.logging.LogUtils.getLogger().error("Interior data quarantined",invalid);}
        if(!data.unsupported){
            // A damaged optional receipt must never quarantine intact legacy plots/sessions.
            var seen=new HashSet<UUID>();
            for(Tag value:tag.getList("recoveries",Tag.TAG_COMPOUND)){
                try{
                    var e=(CompoundTag)value;
                    var owner=e.getUUID("owner");
                    var ref=new ContractReference(e.getUUID("maid"),owner,e.getUUID("binding"),e.getUUID("ticket"));
                    if(!seen.add(ref.binding())){data.removeRecovery(owner,ref.binding());continue;}
                    if(!e.contains("position",Tag.TAG_LONG))continue;
                    data.recovery(owner,new Recovery(ref,e.getUUID("drop"),BlockPos.of(e.getLong("position"))));
                }catch(RuntimeException invalid){
                    com.mojang.logging.LogUtils.getLogger().warn("Ignored invalid interior death-drop receipt");
                }
            }
            data.setDirty(false);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        if(unsupported)throw new IllegalStateException("Refusing to overwrite unreadable interior data");
        tag.putInt("schema",2);tag.putInt("next_index",nextIndex);
        var list=new ListTag();
        plots.forEach((binding,p)->{
            var e=new CompoundTag();if(binding.startsWith("shared:"))e.putBoolean("shared",true);else e.putUUID("binding",UUID.fromString(binding));e.putUUID("owner",p.owner);e.putUUID("maid",p.maid);
            e.putInt("index",p.index);e.putInt("stage",p.generatedStage);e.putString("theme",p.terrainTheme);e.putLong("seed",p.terrainSeed);e.put("home",p.home.save());list.add(e);
        });tag.put("plots",list);
        var visits=new ListTag();sessions.forEach((owner,s)->{var e=new CompoundTag();e.putUUID("owner",owner);e.put("session",s.copy());visits.add(e);});tag.put("sessions",visits);
        var drops=new ListTag();
        recoveries.forEach((owner,byBinding)->byBinding.values().forEach(r->{
            var e=new CompoundTag();var ref=r.ref();
            e.putUUID("owner",owner);e.putUUID("maid",ref.maid());e.putUUID("binding",ref.binding());
            e.putUUID("ticket",ref.ticket());e.putUUID("drop",r.drop());e.putLong("position",r.at().asLong());
            drops.add(e);
        }));
        tag.put("recoveries",drops);return tag;
    }
}
