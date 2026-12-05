package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Black Fox ritual custody, deliberately not connected to a player-facing start until the actual boss is ported.
 * Keeps the exact native stand blade; no combat equipment or reward fabrication. Recovery returns only
 * to the original observed stand, never to a replacement or an occupied slot. Cross-file power-loss
 * ambiguity remains quarantined. There is no automatic grant, boss substitute, or entry command.
 */
public final class NativeBlackFoxEscrow extends SavedData{
    private record Ticket(UUID stand,ResourceKey<Level> dimension,BlockPos anchor,ItemStack blade,boolean active){
        Ticket waiting(){return new Ticket(stand,dimension,anchor,blade,false);}
    }
    private final Map<UUID,Ticket> tickets=new HashMap<>();
    private boolean invalid;
    private CompoundTag original;
    public static NativeBlackFoxEscrow get(MinecraftServer server){
        if(!server.isSameThread())throw new IllegalStateException("Server thread required");
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(NativeBlackFoxEscrow::new,NativeBlackFoxEscrow::load,null),"maid_weapon_native_black_fox_escrow");
    }
    public boolean locked(ItemFrame stand){
        return invalid||tickets.values().stream().anyMatch(t->t.dimension.equals(stand.level().dimension())&&(t.stand.equals(stand.getUUID())||t.anchor.equals(stand.getPos())));
    }
    public static boolean protectedStand(ItemFrame stand){
        return stand.level() instanceof ServerLevel level&&NativeSlashBladeSupport.isStand(stand)&&get(level.getServer()).locked(stand);
    }
    public static void protectFromDamage(net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent event) {
        // SlashBlade's stand attack event only fires while a blade is displayed.
        if (event.getEntity() instanceof ItemFrame stand && protectedStand(stand)) event.setInvulnerable(true);
    }
    public boolean pending(UUID owner){return tickets.containsKey(owner);}
    public static boolean whiteEligible(ServerPlayer p,ItemStack stack){
        if(!NativeShrineOffering.originalHome(p,stack))return false;
        var ref=NativeChannelService.selected(p.getServer(),p.getUUID(),stack);
        return ref!=null&&NativeContractStore.get(p.getServer()).originMatches(ref.maid(),Optional.of(NativeShrineOffering.WHITE_ID));
    }
    private static boolean plainBlack(ItemStack stack){
        return stack.getCount()==1&&NativeSlashBladeSupport.isBlack(stack)
            &&!stack.has(PortDataTypes.CONTRACT_REFERENCE.get())&&!stack.has(PortDataTypes.CONTRACT_CHANNELS.get())
            &&!stack.has(PortDataTypes.WHITE_FOX_HOME.get())&&!com.maidweapon.port.storage.ContractStackDataAccess.hasOwnedData(stack)
            &&!com.maidweapon.port.projection.NativeProjection.isCopy(stack);
    }
    public boolean canBegin(ServerPlayer p,BlockPos bed,ItemFrame stand){
        if(invalid||p==null||bed==null||stand==null||p.getServer()==null||!p.getServer().isSameThread()
            ||!p.isAlive()||p.isSpectator()||p.level()!=stand.level()||stand.isRemoved()
            ||p.distanceToSqr(stand)>100||tickets.containsKey(p.getUUID())||locked(stand)
            ||!NativeSlashBladeSupport.isStand(stand)||!plainBlack(stand.getItem()))return false;
        if(!NativeShrineRitualSites.nearby(p.serverLevel(),bed).contains(stand.getPos()))return false;
        for(int slot=0;slot<p.getInventory().getContainerSize();slot++)if(whiteEligible(p,p.getInventory().getItem(slot)))return true;
        return false;
    }
    // Package-private: only the eventual real encounter start can call this after the dream gate.
    boolean begin(ServerPlayer p,BlockPos bed,ItemFrame stand){
        if(!canBegin(p,bed,stand))return false;
        UUID owner=p.getUUID();
        var ticket=new Ticket(stand.getUUID(),stand.level().dimension(),stand.getPos().immutable(),stand.getItem().copy(),true);
        tickets.put(owner,ticket);setDirty();
        // Persist escrow before removing the source. The lock prevents player interaction while both sides exist.
        p.getServer().overworld().getDataStorage().save();
        stand.setItem(ItemStack.EMPTY);
        return true;
    }
    void settle(MinecraftServer server,UUID owner){
        if(invalid||!tickets.containsKey(owner))return;
        tickets.computeIfPresent(owner,(id,t)->t.waiting());setDirty();retry(server,owner);
    }
    public boolean retry(MinecraftServer server,UUID owner){
        var t=tickets.get(owner);if(invalid||t==null||t.active)return false;
        var level=server.getLevel(t.dimension);
        if(level==null||!level.hasChunkAt(t.anchor)||!(level.getEntity(t.stand) instanceof ItemFrame stand)
            ||!NativeSlashBladeSupport.isStand(stand)||!stand.getPos().equals(t.anchor))return false;
        // Source still present after an interrupted reservation: acknowledge, never mint another copy.
        if(!stand.getItem().isEmpty()&&!ItemStack.isSameItemSameComponents(stand.getItem(),t.blade))return false;
        if(stand.getItem().isEmpty())stand.setItem(t.blade.copy());
        if(!server.saveEverything(true,true,true))return false;
        tickets.remove(owner);setDirty();server.overworld().getDataStorage().save();return true;
    }
    public static void recoverInterrupted(net.neoforged.neoforge.event.server.ServerStartedEvent e){
        if(!NativeSlashBladeSupport.loaded())return;
        var d=get(e.getServer());if(d.invalid)return;
        // Encounters are transient. Retain exact blade if original chunk is not loaded.
        if(!d.tickets.isEmpty()){d.tickets.replaceAll((owner,t)->t.waiting());d.setDirty();}
    }
    public static void retryOnLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e){
        if(NativeSlashBladeSupport.loaded()&&e.getEntity() instanceof ServerPlayer p)get(p.getServer()).retry(p.getServer(),p.getUUID());
    }
    public static void interact(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e){
        if(e.getEntity() instanceof ServerPlayer p&&e.getTarget() instanceof ItemFrame stand&&protectedStand(stand)){
            get(p.getServer()).retry(p.getServer(),p.getUUID());
            if(protectedStand(stand)){e.setCanceled(true);e.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);}
        }
    }
    private static NativeBlackFoxEscrow load(CompoundTag tag,HolderLookup.Provider lookup){
        var d=new NativeBlackFoxEscrow();
        try{
            if(tag.getInt("schema")!=1)throw new IllegalArgumentException("schema");
            var stands=new HashSet<UUID>();
            for(Tag value:tag.getList("tickets",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)value;var id=ResourceLocation.parse(e.getString("dimension"));
                var blade=ItemStack.parse(lookup,e.getCompound("blade")).orElseThrow();
                var stand=e.getUUID("stand");
                if(blade.getCount()!=1||!stands.add(stand))throw new IllegalArgumentException("Invalid escrow");
                var t=new Ticket(stand,ResourceKey.create(Registries.DIMENSION,id),BlockPos.of(e.getLong("anchor")),blade,e.getBoolean("active"));
                if(d.tickets.putIfAbsent(e.getUUID("owner"),t)!=null)throw new IllegalArgumentException("Duplicate owner");
            }
        }catch(RuntimeException error){d.invalid=true;d.original=tag.copy();d.tickets.clear();com.mojang.logging.LogUtils.getLogger().error("Black Fox escrow quarantined",error);}
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        if(invalid)return original.copy();
        tag.putInt("schema",1);var list=new ListTag();
        tickets.forEach((owner,t)->{var e=new CompoundTag();e.putUUID("owner",owner);e.putUUID("stand",t.stand);e.putString("dimension",t.dimension.location().toString());
            e.putLong("anchor",t.anchor.asLong());e.put("blade",t.blade.save(lookup));e.putBoolean("active",t.active);list.add(e);});
        tag.put("tickets",list);return tag;
    }
}
