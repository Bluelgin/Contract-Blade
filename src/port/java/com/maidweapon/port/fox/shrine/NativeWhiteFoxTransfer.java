package com.maidweapon.port.fox.shrine;

import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.oath.NativeOathService;
import com.maidweapon.port.storage.*;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A seal carries only a rotating ledger reference, never a second native maid snapshot.
 * Extraction/import are exclusively the table's two-output operation.
 * No live recall from menu inputs: owner recalls via the ordinary held-weapon entry point first.
 */
public final class NativeWhiteFoxTransfer {
    public static boolean isSeal(ItemStack stack){
        return stack!=null&&!stack.isEmpty()&&NativeContent.WHITE_FOX_SEAL.isBound()&&stack.is(NativeContent.WHITE_FOX_SEAL.get());
    }
    public static boolean selectedWhite(ItemStack stack){
        var c=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        return c!=null&&c.selectedIntrinsic().filter(NativeShrineOffering.WHITE_ID::equals).isPresent();
    }
    public static boolean carriesWhite(ItemStack stack){
        if(stack==null||stack.isEmpty()||!PortDataTypes.CONTRACT_CHANNELS.isBound())return false;
        var c=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        return c!=null&&c.intrinsic().stream().anyMatch(i->i.id().equals(NativeShrineOffering.WHITE_ID));
    }
    private static boolean legal(ServerPlayer p){
        return p!=null&&p.getServer()!=null&&p.getServer().isSameThread()&&p.isAlive()&&!p.isSpectator()&&!NativeOathService.active(p);
    }
    public static boolean canExtract(Player player,ItemStack weapon,ItemStack slab){
        if(!NativeCarriers.formalWeapon(weapon)||!NativeCarriers.accepts(weapon)||!NativeSoulSlabService.empty(slab)
            ||!selectedWhite(weapon))return false;
        var ref=NativeChannelService.displayReference(weapon);
        if(ref==null||!ref.owner().equals(player.getUUID()))return false;
        if(player.level().isClientSide)return true;
        return player instanceof ServerPlayer p&&legal(p)
            &&!com.maidweapon.port.interior.NativeSharedInterior.reserves(p.getServer(),ref)
            &&ref.equals(NativeChannelService.selected(p.getServer(),p.getUUID(),weapon));
    }
    private static ContractReference sealReference(ItemStack seal){
        if(!isSeal(seal)||seal.getCount()!=1||seal.has(PortDataTypes.CONTRACT_CHANNELS.get())
            ||seal.has(PortDataTypes.WHITE_FOX_HOME.get())||ContractStackDataAccess.hasOwnedData(seal)
            ||com.maidweapon.port.projection.NativeProjection.isCopy(seal))return null;
        return seal.get(PortDataTypes.CONTRACT_REFERENCE.get());
    }
    public static boolean canImport(Player player,ItemStack weapon,ItemStack seal){
        var ref=sealReference(seal);
        if(ref==null||!ref.owner().equals(player.getUUID())||!NativeCarriers.formalWeapon(weapon)
            ||!NativeCarriers.accepts(weapon)||weapon.has(PortDataTypes.CONTRACT_REFERENCE.get())
            ||weapon.has(PortDataTypes.CONTRACT_CHANNELS.get())||ContractStackDataAccess.hasOwnedData(weapon))return false;
        // An empty different shrine home cannot impersonate the original.
        if(weapon.has(PortDataTypes.WHITE_FOX_HOME.get())&&!ref.maid().equals(NativeContractStore.intrinsicMaid(weapon.get(PortDataTypes.WHITE_FOX_HOME.get()))))return false;
        if(player.level().isClientSide)return true;
        if(!(player instanceof ServerPlayer p)||!legal(p))return false;
        try{
            var store=NativeContractStore.get(p.getServer());
            return store.photoClaim(ref)==null&&!com.maidweapon.port.interior.NativeSharedInterior.reserves(p.getServer(),ref)
                &&store.originMatches(ref.maid(),Optional.of(NativeShrineOffering.WHITE_ID))
                &&NativeTransferJournal.get(p.getServer()).permitsStored(store,ref);
        }catch(Exception rejected){return false;}
    }
    public static ItemStack extract(ServerPlayer p,ItemStack weapon,ItemStack slab){
        if(!canExtract(p,weapon,slab))return ItemStack.EMPTY;
        try{
            var server=p.getServer();var store=NativeContractStore.get(server);
            var ref=NativeChannelService.selected(server,p.getUUID(),weapon);
            var channels=weapon.get(PortDataTypes.CONTRACT_CHANNELS.get());
            var remaining=channels.intrinsic().stream().filter(c->!c.id().equals(NativeShrineOffering.WHITE_ID)).toList();
            ContractChannels next=remaining.isEmpty()&&channels.external().isEmpty()?null:
                new ContractChannels(channels.external(),remaining,channels.external().isPresent()?Optional.empty():Optional.of(remaining.getFirst().id()));
            var output=new ItemStack(NativeContent.WHITE_FOX_SEAL.get());
            var snapshot=store.readStored(ref);var op=UUID.randomUUID();
            var moved=store.beginWhiteFoxTransfer(ref,op,nextRef ->
                NativeTransferJournal.get(server).writeIntent(nextRef,op,NativeTransferJournal.Kind.CAPTURE,snapshot));
            output.set(PortDataTypes.CONTRACT_REFERENCE.get(),moved);
            store.completeCapture(moved,op);
            if(next==null)weapon.remove(PortDataTypes.CONTRACT_CHANNELS.get());else weapon.set(PortDataTypes.CONTRACT_CHANNELS.get(),next);
            slab.shrink(1);
            return output;
        }catch(Exception failure){com.mojang.logging.LogUtils.getLogger().warn("White Fox extraction quarantined",failure);return ItemStack.EMPTY;}
    }
    public static boolean importInto(ServerPlayer p,ItemStack weapon,ItemStack seal){
        if(!canImport(p,weapon,seal))return false;
        try{
            var server=p.getServer();var store=NativeContractStore.get(server);
            var ref=sealReference(seal);var snapshot=store.readStored(ref);var op=UUID.randomUUID();
            var moved=store.beginWhiteFoxTransfer(ref,op,nextRef ->
                NativeTransferJournal.get(server).writeIntent(nextRef,op,NativeTransferJournal.Kind.CAPTURE,snapshot));
            var next=new ContractChannels(Optional.empty(),List.of(new ContractChannels.Intrinsic(NativeShrineOffering.WHITE_ID,moved)),Optional.of(NativeShrineOffering.WHITE_ID));
            store.completeCapture(moved,op);
            weapon.set(PortDataTypes.CONTRACT_CHANNELS.get(),next);seal.shrink(1);
            return true;
        }catch(Exception failure){com.mojang.logging.LogUtils.getLogger().warn("White Fox import quarantined",failure);return false;}
    }
    private NativeWhiteFoxTransfer(){}
}
