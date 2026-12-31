package com.maidweapon.port.recovery;

import com.maidweapon.port.fox.challenge.BlackFoxPlayerCheckpoint;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.storage.NativeContractStore.PhotoClaim;
import com.maidweapon.port.storage.NativeContractStore.PhotoStage;
import com.maidweapon.port.storage.NativeTransferJournal;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** A photo is another view of the same STORED authority, not another maid snapshot. */
public final class NativeRecoveryPhoto {
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final String PREFIX="maid_weapon.recovery_photo.";
    private static final String COMMAND="/maidweapon recoverphoto";
    private static final ThreadLocal<Integer> POSSIBLE_REPLACEMENT=ThreadLocal.withInitial(()->0);
    public static void withPossibleReplacement(Runnable action){
        int prior=POSSIBLE_REPLACEMENT.get();POSSIBLE_REPLACEMENT.set(prior+1);
        try{action.run();}finally{if(prior==0)POSSIBLE_REPLACEMENT.remove();else POSSIBLE_REPLACEMENT.set(prior);}
    }
    public record VerifiedBreak(MinecraftServer server,UUID owner,ItemStack original,
            java.util.List<NativeChannelService.DestructionEntry> entries,ServerPlayer holder,boolean checkpointConfirmed) {}

    public static boolean authorizes(MinecraftServer server,ItemStack stack) {
        var ref=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
        try{
            var store=NativeContractStore.get(server);
            if(ref==null){
                var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
                if(channels==null)return true;
                if(channels.external().isPresent()&&store.photoClaim(channels.external().get())!=null)return false;
                for(var c:channels.intrinsic())if(store.photoClaim(c.reference())!=null)return false;
                return true;
            }
            var mark=store.photoClaim(ref);
            boolean photo=NativeSoulSlabService.recoveryPhoto(stack);
            return mark==null?!photo:photo&&mark.stage()==PhotoStage.DELIVERED;
        }catch(RuntimeException malformed){return false;}
    }

    public static VerifiedBreak prepare(ItemStack stack,net.minecraft.world.entity.LivingEntity holder,int count) {
        if(POSSIBLE_REPLACEMENT.get()!=0||!(holder instanceof ServerPlayer p)||!connected(p)||stack.getCount()!=1||count!=1
                ||(p.getMainHandItem()!=stack&&p.getOffhandItem()!=stack))return null;
        return prepareExact(p.getServer(),p.getUUID(),stack,p);
    }

    /** Called solely inside native ItemEntity's lethal fire/explosion discard branch. */
    public static VerifiedBreak prepareDropped(net.minecraft.world.entity.item.ItemEntity entity,
            net.minecraft.world.damagesource.DamageSource source) {
        if(!(entity.level() instanceof net.minecraft.server.level.ServerLevel level)||entity.isRemoved()||!entity.isAddedToLevel()
                ||level.getEntity(entity.getUUID())!=entity
                ||!level.getServer().isSameThread()||!(source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                    ||source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)))return null;
        var item=entity.getItem();
        var ref=NativeChannelService.displayReference(item);
        return ref==null?null:prepareExact(level.getServer(),ref.owner(),item,null);
    }

    private static VerifiedBreak prepareExact(MinecraftServer server,UUID owner,ItemStack stack,ServerPlayer holder) {
        var entries=NativeChannelService.destructionEntries(server,owner,stack);
        if(entries.isEmpty())return null;
        var store=NativeContractStore.get(server);
        var staged=new java.util.ArrayList<ContractReference>();
        try{
            var journal=NativeTransferJournal.get(server);
            var channelData=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
            var single=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
            for(var entry:entries){
                if(entry.live())continue;
                var ref=entry.ref();
                store.preparePhoto(ref);staged.add(ref);
            }
            if(!staged.isEmpty()){
                // A store-only flush cannot prove an earlier entity removal reached
                // disk. Checkpoint world/entity/player state before allowing a
                // previous-session snapshot to become a recovery photo.
                if(!server.saveEverything(true,true,true))throw new java.io.IOException("Carrier checkpoint did not complete");
                if(stack.isEmpty()||stack.getCount()!=1||!java.util.Objects.equals(channelData,stack.get(PortDataTypes.CONTRACT_CHANNELS.get()))
                    ||!java.util.Objects.equals(single,stack.get(PortDataTypes.CONTRACT_REFERENCE.get()))
                    ||holder!=null&&(holder.getMainHandItem()!=stack&&holder.getOffhandItem()!=stack))
                    throw new java.io.IOException("Carrier changed during checkpoint");
                for(var ref:staged){
                    for(var level:server.getAllLevels())if(level.getEntity(ref.maid())!=null)
                        throw new java.io.IOException("Stored maid already present");
                    store.confirmPhoto(server,store.photoClaim(ref));
                    journal.markStoredAfterFlush(store,ref);
                    if(!journal.permitsStored(store,ref))throw new java.io.IOException("Capture not safely journalled");
                }
            }
            return new VerifiedBreak(server,owner,stack,entries,holder,true);
        }catch(Exception failure){
            // Native item behavior still runs. If it survives, cancel the
            // preparation; if actually consumed, retain a diagnostic PREPARED
            // record rather than silently discarding the only recovery evidence.
            LOG.warn("Unable to confirm carrier recovery checkpoint",failure);
            var retained=entries.stream().filter(e->e.live()||staged.contains(e.ref())).toList();
            return retained.isEmpty()?null:new VerifiedBreak(server,owner,stack,retained,holder,false);
        }
    }

    public static void consumed(VerifiedBreak attempt,ItemStack stack) {
        if(attempt!=null)finish(attempt,stack==attempt.original()&&stack.isEmpty());
    }

    public static void consumedDropped(VerifiedBreak attempt,net.minecraft.world.entity.item.ItemEntity entity) {
        if(attempt!=null)finish(attempt,entity.isRemoved()
                &&entity.getRemovalReason()==net.minecraft.world.entity.Entity.RemovalReason.DISCARDED
                &&entity.getItem()==attempt.original());
    }

    private static void finish(VerifiedBreak attempt,boolean destroyed) {
        var server=attempt.server();var store=NativeContractStore.get(server);
        for(var entry:attempt.entries()){
            var ref=entry.ref();
            try{
                var holder=attempt.holder()!=null?attempt.holder():server.getPlayerList().getPlayer(attempt.owner());
                if(!destroyed||holder!=null&&hasOriginal(holder,ref)){
                    if(!entry.live())store.cancelPreparedPhoto(ref);continue;
                }
                if(entry.live()){
                    var maid=NativeChannelService.findLive(server,attempt.owner(),ref);
                    store.releaseDestroyedLive(ref);store.confirmDestroyedLive(server,ref);
                    com.maidweapon.port.interior.NativeSharedInterior.confirmedDestruction(server,ref);
                    if(maid!=null){
                        com.maidweapon.port.projection.NativeProjectionService.clear(maid);
                        maid.getPersistentData().remove("MaidWeaponCompanion");
                        maid.getPersistentData().remove("MaidWeaponResidenceChoice");
                    }
                    continue;
                }
                if(!attempt.checkpointConfirmed()){
                    // No available claim can be issued from an incomplete checkpoint.
                    // Retain the prepared identity and display an explicit HOLD on login.
                    store.confirmPhoto(server,store.photoClaim(ref));
                    continue;
                }
                store.advancePhoto(ref,PhotoStage.PREPARED,PhotoStage.AVAILABLE,-1);
                store.confirmPhoto(server,store.photoClaim(ref));
                com.maidweapon.port.interior.NativeSharedInterior.confirmedDestruction(server,ref);
                var player=server.getPlayerList().getPlayer(attempt.owner());
                if(player!=null)notify(player,store.photoClaim(ref));
            }catch(Exception failure){LOG.warn("Carrier recovery not confirmed after terminal destruction {}",ref.maid(),failure);}
        }
    }

    private static boolean connected(ServerPlayer p){
        return p.connection!=null&&p.getServer()!=null&&p.getServer().isSameThread();
    }
    private static boolean legal(ServerPlayer p){
        return connected(p)&&p.isAlive()&&!p.isSpectator();
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("maidweapon")
                .then(Commands.literal("recoverphoto")
                        .executes(ctx -> list(ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("receipt",UuidArgument.uuid())
                                .executes(ctx -> claim(ctx.getSource().getPlayerOrException(),
                                        UuidArgument.getUuid(ctx,"receipt"))))));
    }

    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(!(event.getEntity() instanceof ServerPlayer p)||!connected(p))return;
        try{listAvailable(p,false);}catch(Exception failure){LOG.warn("Cannot reconcile photo notices on login",failure);}
    }
    private static int list(ServerPlayer p) {
        try{return listAvailable(p,true);}
        catch(Exception failure){LOG.warn("Photo list unavailable",failure);return unavailable(p);}
    }

    private static int listAvailable(ServerPlayer p,boolean onDemand) {
        var store=NativeContractStore.get(p.getServer());int shown=0,unconfirmed=0;
        for(var claim:store.photoClaims(p.getUUID())){
            if(claim.stage()==PhotoStage.PREPARED){
                // After an interrupted break, only the actual surviving blade can cancel a preparation.
                if(hasOriginal(p,claim.ref()))store.cancelPreparedPhoto(claim.ref());
                else unconfirmed++;
                continue;
            }
            if(shown++<8)notify(p,claim);
        }
        if(shown>8)p.sendSystemMessage(Component.translatable(PREFIX+"more",shown-8));
        if(unconfirmed>0)p.sendSystemMessage(Component.translatable(PREFIX+"unconfirmed",unconfirmed));
        if(shown==0&&unconfirmed==0&&onDemand)p.sendSystemMessage(Component.translatable(PREFIX+"none"));
        return shown;
    }
    private static boolean hasOriginal(ServerPlayer p,ContractReference ref){
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var item=p.getInventory().getItem(i);
            if(!com.maidweapon.port.item.NativeCarriers.formalWeapon(item))continue;
            var channels=item.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(ref.equals(item.get(PortDataTypes.CONTRACT_REFERENCE.get()))
                    ||channels!=null&&(channels.external().filter(ref::equals).isPresent()
                    ||channels.intrinsic().stream().anyMatch(c->c.reference().equals(ref))))return true;
        }
        return false;
    }

    private static void notify(ServerPlayer p,PhotoClaim receipt){
        var ref=receipt.ref();
        var name=NativeContractStore.get(p.getServer()).readStoredDisplayName(ref,p.registryAccess());
        var label=name.isBlank()?Component.translatable(PREFIX+"maid"):Component.literal(name);
        var button=Component.translatable(PREFIX+"button").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,COMMAND+" "+ref.ticket()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,Component.translatable(PREFIX+"hover"))));
        p.sendSystemMessage(Component.translatable(PREFIX+"available",label,button));
    }

    private static int claim(ServerPlayer p,UUID ticket) {
        if(!legal(p)||p.containerMenu!=p.inventoryMenu)return unavailable(p);
        var server=p.getServer();
        boolean needsDisconnect=false;
        try{
            var store=NativeContractStore.get(server);
            var claim=store.photoClaims(p.getUUID()).stream().filter(x -> ticket.equals(x.ref().ticket())).findFirst().orElse(null);
            if(claim==null||claim.stage()==PhotoStage.PREPARED)return unavailable(p);
            var ref=claim.ref();
            if(!NativeTransferJournal.get(server).permitsStored(store,ref))return unavailable(p);
            for(var level:server.getAllLevels())if(level.getEntity(ref.maid())!=null)return unavailable(p);

            var inventory=p.getInventory();
            if(claim.stage()==PhotoStage.AVAILABLE){
                int slot=inventory.getFreeSlot();
                if(slot<0){p.sendSystemMessage(Component.translatable(PREFIX+"full"));return 0;}
                store.advancePhoto(ref,PhotoStage.AVAILABLE,PhotoStage.DELIVERING,slot);
                claim=store.photoClaim(ref);
                store.confirmPhoto(server,claim);
            }

            int slot=claim.slot();
            for(int i=0;i<inventory.getContainerSize();i++){
                var other=inventory.getItem(i);
                if(i!=slot&&NativeSoulSlabService.recoveryPhoto(other)&&ref.equals(other.get(PortDataTypes.CONTRACT_REFERENCE.get())))
                    return unavailable(p);
            }
            var present=inventory.getItem(slot);
            // From here a modded inventory may perform a partial mutation before throwing.
            // Never resume gameplay without the durable player's exact reserved slot.
            needsDisconnect=true;
            if(present.isEmpty())inventory.setItem(slot,NativeSoulSlabService.recoveryPhoto(ref,store.readStored(ref)));
            else if(!NativeSoulSlabService.recoveryPhoto(present)||!ref.equals(present.get(PortDataTypes.CONTRACT_REFERENCE.get())))
                return unavailable(p);
            inventory.setChanged();
            BlackFoxPlayerCheckpoint.confirm(p);
            store.advancePhoto(ref,PhotoStage.DELIVERING,PhotoStage.DELIVERED,-1);
            store.confirmPhoto(server,store.photoClaim(ref));
            needsDisconnect=false;
            try{
                p.sendSystemMessage(Component.translatable(PREFIX+"received"));
                if(!store.photoClaims(p.getUUID()).isEmpty())listAvailable(p,false);
            }catch(RuntimeException presentation){LOG.warn("Confirmed photo delivery notification failed",presentation);}
            return 1;
        }catch(Exception failure){
            LOG.warn("Break photo delivery not confirmed",failure);
            // No gameplay after a partial save until the persisted slot can be inspected again.
            if(needsDisconnect&&p.connection!=null)p.connection.disconnect(Component.translatable(PREFIX+"retry_login"));
            return unavailable(p);
        }
    }
    private static int unavailable(ServerPlayer p){p.sendSystemMessage(Component.translatable(PREFIX+"unavailable"));return 0;}
    private NativeRecoveryPhoto(){}
}
