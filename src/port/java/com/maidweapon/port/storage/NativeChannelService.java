package com.maidweapon.port.storage;

import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.init.ProbeItems;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Sealed-only channel selection and shared authority resolution.
 * Never creates a contract or transfers ownership. Entity mutation belongs to the lifecycle.
 */
public final class NativeChannelService {
    private static boolean valid(MinecraftServer server,UUID owner,ItemStack stack) {
        return server!=null && server.isSameThread() && owner!=null && stack!=null
            && stack.getCount()==1 && com.maidweapon.port.item.NativeCarriers.accepts(stack)
            && !ContractStackDataAccess.hasOwnedData(stack)
            && com.maidweapon.port.recovery.NativeRecoveryPhoto.authorizes(server,stack)
            && com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow.permitsCarrier(server,owner,stack);
    }
    private static boolean sealed(MinecraftServer server,UUID owner,ContractReference ref,Optional<ResourceLocation> origin) throws java.io.IOException {
        if(ref==null || !owner.equals(ref.owner())) return false;
        var store=NativeContractStore.get(server);
        var v=store.inspect(ref.maid());
        return v!=null && v.phase()==NativeContractStore.Phase.STORED && owner.equals(v.owner())
            && ref.binding().equals(v.binding()) && ref.ticket().equals(v.ticket())
            && store.originMatches(ref.maid(),origin) && NativeTransferJournal.get(server).permitsStored(store,ref);
    }
    private static boolean allSealed(MinecraftServer server,UUID owner,ContractChannels channels) throws java.io.IOException {
        if(channels.external().isPresent() && !sealed(server,owner,channels.external().get(),Optional.empty()))return false;
        for(var channel:channels.intrinsic()) if(!sealed(server,owner,channel.reference(),Optional.of(channel.id())))return false;
        return true;
    }
    /** Validate dormant entries and selected live lease before recall. */
    public static ContractReference recall(MinecraftServer server,UUID owner,ItemStack stack,UUID maid) {
        try {
            if(!valid(server,owner,stack)||stack.has(PortDataTypes.CONTRACT_REFERENCE.get()))return null;
            var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(channels==null)return null;
            var ref=channels.selected().orElse(null);
            if(ref==null||!owner.equals(ref.owner())||!maid.equals(ref.maid())
                ||!NativeContractStore.get(server).matchesLiveLease(ref)||!NativeContractStore.get(server).originMatches(maid,channels.selectedIntrinsic())||!NativeTransferJournal.get(server).permits(maid))return null;
            if(channels.external().isPresent()&&!channels.external().get().equals(ref)&&!sealed(server,owner,channels.external().get(),Optional.empty()))return null;
            for(var c:channels.intrinsic())if(!c.reference().equals(ref)&&!sealed(server,owner,c.reference(),Optional.of(c.id())))return null;
            return ref;
        }catch(java.io.IOException|RuntimeException rejected){return null;}
    }
    /** Convert the existing sealed ordinary contract without touching foreign components. */
    public static boolean convertExternal(MinecraftServer server,UUID owner,ItemStack stack) {
        if(!valid(server,owner,stack)||stack.has(PortDataTypes.CONTRACT_CHANNELS.get())
                ||com.maidweapon.port.tlm.NativeSoulSlabService.recoveryPhoto(stack))return false;
        var ref=selected(server,owner,stack);
        if(ref==null)return false;
        stack.set(PortDataTypes.CONTRACT_CHANNELS.get(),new ContractChannels(Optional.of(ref),java.util.List.of(),Optional.empty()));
        stack.remove(PortDataTypes.CONTRACT_REFERENCE.get());
        return true;
    }
    public static boolean cycle(MinecraftServer server,UUID owner,ItemStack stack) {
        if(!valid(server,owner,stack))return false;
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        if(channels==null)return convertExternal(server,owner,stack);
        var options=new java.util.ArrayList<Optional<ResourceLocation>>();
        if(channels.external().isPresent())options.add(Optional.empty());
        for(var c:channels.intrinsic())options.add(Optional.of(c.id()));
        if(options.size()<2)return false;
        int index=options.indexOf(channels.selectedIntrinsic());
        return select(server,owner,stack,options.get((index+1)%options.size()));
    }
    /** Client-side display hint only. Never use to grant gameplay authority. */
    public static ContractReference displayReference(ItemStack stack) {
        if(stack==null || stack.isEmpty())return null;
        var single=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        return channels==null?single:single==null?channels.selected().orElse(null):null;
    }
    /** Resolve actual selected live maid on the server, with dormant channels validated. */
    public static com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid selectedLive(
        MinecraftServer server,UUID owner,ItemStack stack) {
        if(!valid(server,owner,stack)||stack.has(PortDataTypes.CONTRACT_REFERENCE.get()))return null;
        var ref=displayReference(stack);
        if(ref==null)return null;
        if(recall(server,owner,stack,ref.maid())==null){
            if(!com.maidweapon.port.recovery.NativeLiveReconciliation.acknowledge(server,owner,stack)
                ||recall(server,owner,stack,ref.maid())==null)return null;
        }
        return findLive(server,owner,ref);
    }

    /** Read an already verified lease, without acknowledging incomplete transfers. */
    public static com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid findLive(
        MinecraftServer server,UUID owner,ContractReference ref) {
        if(server==null||!server.isSameThread()||ref==null||!ref.owner().equals(owner)
            ||!NativeContractStore.get(server).matchesLiveLease(ref))return null;
        com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid found=null;
        for(var level:server.getAllLevels()){
            var entity=level.getEntity(ref.maid());
            if(entity==null)continue;
            if(found!=null||!(entity instanceof com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid m)
                ||m.isRemoved()||!m.isAlive()||!owner.equals(m.getOwnerUUID())||!m.hasData(PortDataTypes.MAID_BINDING)
                ||!ref.binding().equals(m.getData(PortDataTypes.MAID_BINDING)))return null;
            found=m;
        }
        return found;
    }
    /** Every authoritative channel for one server-observed inventory stack. */
    public record RecoveryEntry(ContractReference reference,
        com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid live){}
    public static java.util.List<RecoveryEntry> recoveryEntries(MinecraftServer server,UUID owner,ItemStack stack) {
        try{
            if(!valid(server,owner,stack))return java.util.List.of();
            var single=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
            var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(channels==null)return sealed(server,owner,single,Optional.empty())?java.util.List.of(new RecoveryEntry(single,null)):java.util.List.of();
            if(single!=null)return java.util.List.of();
            var refs=new java.util.LinkedHashMap<ContractReference,Optional<ResourceLocation>>();
            channels.external().ifPresent(r->refs.put(r,Optional.empty()));
            for(var c:channels.intrinsic())refs.put(c.reference(),Optional.of(c.id()));
            var selected=channels.selected().orElse(null);
            var result=new java.util.ArrayList<RecoveryEntry>();
            for(var entry:refs.entrySet()){
                var r=entry.getKey();
                if(sealed(server,owner,r,entry.getValue())){result.add(new RecoveryEntry(r,null));continue;}
                if(!r.equals(selected)||recall(server,owner,stack,r.maid())==null)return java.util.List.of();
                var live=selectedLive(server,owner,stack);
                if(live!=null)result.add(new RecoveryEntry(r,live));
                // Unloaded selected live entity earns no recovery. Dormant sealed channels remain valid.
            }
            return java.util.List.copyOf(result);
        }catch(java.io.IOException|RuntimeException rejected){return java.util.List.of();}
    }
    /** Raw identity inspection; callers must subsequently verify store/journal authority. */
    public record InteriorChannel(ContractReference ref,Optional<ResourceLocation> origin){}
    public static java.util.List<InteriorChannel> interiorChannels(ItemStack stack){
        if(stack==null||stack.isEmpty())return java.util.List.of();
        var single=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        if(channels==null)return single==null?java.util.List.of():java.util.List.of(new InteriorChannel(single,Optional.empty()));
        if(single!=null)return java.util.List.of();
        var result=new java.util.ArrayList<InteriorChannel>();
        channels.external().ifPresent(r->result.add(new InteriorChannel(r,Optional.empty())));
        for(var c:channels.intrinsic())result.add(new InteriorChannel(c.reference(),Optional.of(c.id())));
        return java.util.List.copyOf(result);
    }
    /** Only shared session lifecycle may allow multiple simultaneous live channels. */
    public static boolean interiorAuthorized(MinecraftServer server,UUID owner,ItemStack stack,ContractReference target,boolean live){
        try{
            if(!valid(server,owner,stack)||!com.maidweapon.port.item.NativeCarriers.formalWeapon(stack))return false;
            var channels=interiorChannels(stack);boolean found=false;var store=NativeContractStore.get(server);
            for(var c:channels){
                var r=c.ref();if(!owner.equals(r.owner())||!store.originMatches(r.maid(),c.origin()))return false;
                if(r.equals(target)){
                    found=true;
                    if(live){if(!com.maidweapon.port.interior.NativeSharedInterior.authorizes(server,r)||!store.matchesLiveLease(r)||!interiorLiveJournal(server,r))return false;}
                    else if(!sealed(server,owner,r,c.origin()))return false;
                }else if(!sealed(server,owner,r,c.origin())
                        &&!(com.maidweapon.port.interior.NativeSharedInterior.authorizes(server,r)&&store.matchesLiveLease(r)&&interiorLiveJournal(server,r)))return false;
            }
            return found;
        }catch(java.io.IOException|RuntimeException rejected){return false;}
    }
    /** Read-only hover proof for a selected member during a shared visit.
     * Never acknowledges a live journal, changes selection or grants gameplay authority. */
    public static int interiorDisplayState(MinecraftServer server,UUID owner,ItemStack stack,ContractReference target){
        try{
            if(!valid(server,owner,stack)||target==null||!target.equals(displayReference(stack))
                    ||!com.maidweapon.port.interior.NativeSharedInterior.authorizes(server,target))return 0;
            var store=NativeContractStore.get(server);int state=0;
            for(var c:interiorChannels(stack)){
                var r=c.ref();if(!store.originMatches(r.maid(),c.origin())||!owner.equals(r.owner()))return 0;
                int phase=sealed(server,owner,r,c.origin())?1:com.maidweapon.port.interior.NativeSharedInterior.authorizes(server,r)
                    &&store.matchesLiveLease(r)&&NativeTransferJournal.get(server).permits(r.maid())?2:0;
                if(phase==0)return 0;if(r.equals(target))state=phase;
            }
            return state;
        }catch(java.io.IOException|RuntimeException invalid){return 0;}
    }
    private static boolean interiorLiveJournal(MinecraftServer server,ContractReference r) throws java.io.IOException {
        if(NativeTransferJournal.get(server).permits(r.maid()))return true;
        var maid=findLive(server,r.owner(),r);
        return maid!=null&&com.maidweapon.port.interior.NativeSharedInterior.resident(maid)&&com.maidweapon.port.recovery.NativeLiveReconciliation.acknowledge(server,r.maid());
    }
    /** Exact channels of a terminally destroyed physical weapon, not a break event. */
    public record DestructionEntry(ContractReference ref,boolean live){}
    public static java.util.List<DestructionEntry> destructionEntries(MinecraftServer server,UUID owner,ItemStack stack) {
        try{
            if(!valid(server,owner,stack)||!com.maidweapon.port.item.NativeCarriers.formalWeapon(stack))return java.util.List.of();
            var single=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
            var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(channels!=null&&single!=null)return java.util.List.of();
            var refs=new java.util.LinkedHashMap<ContractReference,Optional<ResourceLocation>>();
            if(channels==null){if(single==null)return java.util.List.of();refs.put(single,Optional.empty());}
            else {
                channels.external().ifPresent(r->refs.put(r,Optional.empty()));
                for(var c:channels.intrinsic())refs.put(c.reference(),Optional.of(c.id()));
            }
            var store=NativeContractStore.get(server);var result=new java.util.ArrayList<DestructionEntry>();
            for(var pair:refs.entrySet()){
                var r=pair.getKey();var origin=pair.getValue();
                if(!owner.equals(r.owner())||!store.originMatches(r.maid(),origin))return java.util.List.of();
                if(origin.isPresent()&&!origin.get().equals(com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID)
                    &&!origin.get().equals(ResourceLocation.parse("maid_weapon:black_fox")))return java.util.List.of();
                if(sealed(server,owner,r,origin)){
                    for(var level:server.getAllLevels())if(level.getEntity(r.maid())!=null)return java.util.List.of();
                    result.add(new DestructionEntry(r,false));
                }else if(channels!=null&&(channels.selected().filter(r::equals).isPresent()||com.maidweapon.port.interior.NativeSharedInterior.authorizes(server,r))&&store.matchesLiveLease(r)){
                    // LIVE is ledger authority, even when the actual maid is unloaded.
                    // No snapshot, absence inference or new entity is involved.
                    result.add(new DestructionEntry(r,true));
                }else return java.util.List.of();
            }
            return java.util.List.copyOf(result);
        }catch(java.io.IOException|RuntimeException rejected){return java.util.List.of();}
    }
    public static ContractReference selected(MinecraftServer server,UUID owner,ItemStack stack) {
        try{
            if(!valid(server,owner,stack))return null;
            var single=stack.get(PortDataTypes.CONTRACT_REFERENCE.get());
            var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(channels==null){
                var origin=com.maidweapon.port.tlm.NativeSoulSlabService.recoveryPhoto(stack)&&single!=null
                    ?NativeContractStore.get(server).recoveryOrigin(single.maid()):Optional.<ResourceLocation>empty();
                return sealed(server,owner,single,origin)?single:null;
            }
            if(single!=null || !allSealed(server,owner,channels))return null;
            return channels.selected().orElse(null);
        }catch(java.io.IOException|RuntimeException rejected){return null;}
    }
    public static boolean select(MinecraftServer server,UUID owner,ItemStack stack,Optional<ResourceLocation> id) {
        try{
            if(!valid(server,owner,stack)||stack.has(PortDataTypes.CONTRACT_REFERENCE.get()))return false;
            var old=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
            if(old==null || !allSealed(server,owner,old))return false;
            var next=old.select(id);
            if(next.selected().isEmpty())return false;
            stack.set(PortDataTypes.CONTRACT_CHANNELS.get(),next);
            return true;
        }catch(java.io.IOException|RuntimeException rejected){return false;}
    }
    /** Client choice is a pair of opaque tickets, never an origin ID or a new reference.
     * Revalidate the whole carrier and reject stale screen selections.
     */
    public static boolean selectByTicket(MinecraftServer server,UUID owner,ItemStack stack,UUID expected,UUID target) {
        if(expected==null||target==null||expected.equals(target)||!valid(server,owner,stack))return false;
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        if(channels==null)return false;
        var current=selected(server,owner,stack);
        if(current==null||!expected.equals(current.ticket()))return false;
        if(channels.external().filter(r->target.equals(r.ticket())).isPresent())
            return select(server,owner,stack,Optional.empty());
        for(var channel:channels.intrinsic())
            if(target.equals(channel.reference().ticket()))return select(server,owner,stack,Optional.of(channel.id()));
        return false;
    }
    private NativeChannelService(){}
}
