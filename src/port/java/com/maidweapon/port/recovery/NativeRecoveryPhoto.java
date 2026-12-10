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
    public record VerifiedBreak(ServerPlayer owner,ContractReference ref) {}

    public static boolean authorizes(MinecraftServer server,ItemStack stack) {
        var ref=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
        try{
            var store=NativeContractStore.get(server);
            if(ref==null){
                var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
                return channels==null||channels.external().isEmpty()||store.photoClaim(channels.external().get())==null;
            }
            var mark=store.photoClaim(ref);
            boolean photo=NativeSoulSlabService.recoveryPhoto(stack);
            return mark==null?!photo:photo&&mark.stage()==PhotoStage.DELIVERED;
        }catch(RuntimeException malformed){return false;}
    }

    public static VerifiedBreak prepare(ItemStack stack,net.minecraft.world.entity.LivingEntity holder,int count) {
        if(!(holder instanceof ServerPlayer p)||!legal(p)||stack.getCount()!=1||count!=1
                ||(p.getMainHandItem()!=stack&&p.getOffhandItem()!=stack))return null;
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        if(channels!=null&&(!channels.intrinsic().isEmpty()||channels.external().isEmpty()))return null;
        var server=p.getServer();
        try{
            if(!com.maidweapon.port.item.NativeCarriers.ordinaryTableWeapon(stack))return null;
            var ref=NativeChannelService.selected(server,p.getUUID(),stack);
            if(ref==null)return null;
            for(var level:server.getAllLevels())if(level.getEntity(ref.maid())!=null)return null;
            var store=NativeContractStore.get(server);
            store.preparePhoto(ref);
            // Preserve the snapshot and identity before the irreversible inventory mutation.
            store.confirmPhoto(server,store.photoClaim(ref));
            var journal=NativeTransferJournal.get(server);
            journal.markStoredAfterFlush(store,ref);
            if(!journal.permitsStored(store,ref))throw new java.io.IOException("Capture not safely journalled");
            return new VerifiedBreak(p,ref);
        }catch(Exception failure){
            LOG.warn("Unable to prepare ordinary blade photo",failure);
            return null;
        }
    }

    public static void consumed(VerifiedBreak attempt,ItemStack stack) {
        if(attempt==null)return;
        var p=attempt.owner();var server=p.getServer();var ref=attempt.ref();
        try{
            var store=NativeContractStore.get(server);
            if(!stack.isEmpty()){store.cancelPreparedPhoto(ref);return;}
            store.advancePhoto(ref,PhotoStage.PREPARED,PhotoStage.AVAILABLE,-1);
            store.confirmPhoto(server,store.photoClaim(ref));
            notify(p,store.photoClaim(ref));
        }catch(Exception failure){LOG.warn("Blade photo recovery not confirmed after shrink",failure);}
    }

    private static boolean legal(ServerPlayer p){
        return p.connection!=null&&p.getServer()!=null&&p.getServer().isSameThread()&&p.isAlive()&&!p.isSpectator();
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
        if(!(event.getEntity() instanceof ServerPlayer p)||!legal(p))return;
        try{listAvailable(p,false);}catch(Exception failure){LOG.warn("Cannot reconcile photo notices on login",failure);}
    }
    private static int list(ServerPlayer p) {
        try{return listAvailable(p,true);}
        catch(Exception failure){LOG.warn("Photo list unavailable",failure);return unavailable(p);}
    }

    private static int listAvailable(ServerPlayer p,boolean onDemand) {
        var store=NativeContractStore.get(p.getServer());int shown=0;
        for(var claim:store.photoClaims(p.getUUID())){
            if(claim.stage()==PhotoStage.PREPARED){
                // After an interrupted break, only the actual surviving blade can cancel a preparation.
                if(hasOriginal(p,claim.ref()))store.cancelPreparedPhoto(claim.ref());
                continue;
            }
            if(shown++<8)notify(p,claim);
        }
        if(shown==0&&onDemand)p.sendSystemMessage(Component.translatable(PREFIX+"none"));
        return shown;
    }
    private static boolean hasOriginal(ServerPlayer p,ContractReference ref){
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var item=p.getInventory().getItem(i);
            if(com.maidweapon.port.item.NativeCarriers.ordinaryTableWeapon(item)
                    &&ref.equals(NativeChannelService.displayReference(item)))return true;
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
            if(present.isEmpty())inventory.setItem(slot,NativeSoulSlabService.recoveryPhoto(ref,store.readStored(ref)));
            else if(!NativeSoulSlabService.recoveryPhoto(present)||!ref.equals(present.get(PortDataTypes.CONTRACT_REFERENCE.get())))
                return unavailable(p);
            needsDisconnect=true;
            inventory.setChanged();
            BlackFoxPlayerCheckpoint.confirm(p);
            store.advancePhoto(ref,PhotoStage.DELIVERING,PhotoStage.DELIVERED,-1);
            store.confirmPhoto(server,store.photoClaim(ref));
            p.sendSystemMessage(Component.translatable(PREFIX+"received"));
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
