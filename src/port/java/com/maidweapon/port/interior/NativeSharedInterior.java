package com.maidweapon.port.interior;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.storage.*;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A shared player plot contains real native leases, never a second entity snapshot.
 * Only a key request scans inventory; every subsequent operation uses the durable visit roster.
 */
public final class NativeSharedInterior {
    private static final String MARKER="MaidWeaponSharedInterior";
    private static final int MAX_MEMBERS=41*(ContractChannels.MAX_INTRINSIC+1);
    private record Member(ContractReference ref,Optional<ResourceLocation> origin){}
    private record Located(ItemStack stack,Member member){}
    private static List<Member> members(UUID owner,CompoundTag session){
        if(!session.getBoolean("shared")||!(session.get("members") instanceof ListTag roster)
                ||(!roster.isEmpty()&&roster.getElementType()!=Tag.TAG_COMPOUND)||roster.size()>MAX_MEMBERS)
            throw new IllegalArgumentException("Invalid shared visit roster");
        var result=new ArrayList<Member>();var maids=new HashSet<UUID>();var bindings=new HashSet<UUID>();
        for(var value:roster){
            var e=(CompoundTag)value;
            if(!e.contains("origin",Tag.TAG_STRING))throw new IllegalArgumentException("Missing native origin");
            var ref=new ContractReference(e.getUUID("maid"),owner,e.getUUID("binding"),e.getUUID("ticket"));
            var origin=e.getString("origin");
            if(!maids.add(ref.maid())||!bindings.add(ref.binding()))throw new IllegalArgumentException("Duplicate resident");
            result.add(new Member(ref,origin.isEmpty()?Optional.empty():Optional.of(ResourceLocation.parse(origin))));
        }
        return result;
    }
    static boolean validSession(UUID owner,CompoundTag session){
        try{members(owner,session);return true;}catch(RuntimeException ex){return false;}
    }
    private static void roster(CompoundTag session,List<Member> list){
        var tags=new ListTag();
        for(var member:list){
            var r=member.ref();var e=new CompoundTag();
            e.putUUID("maid",r.maid());e.putUUID("binding",r.binding());e.putUUID("ticket",r.ticket());
            e.putString("origin",member.origin().map(ResourceLocation::toString).orElse(""));tags.add(e);
        }
        session.put("members",tags);
    }
    public static boolean authorizes(MinecraftServer server,ContractReference ref){
        if(server==null||!server.isSameThread()||ref==null)return false;
        var s=ContractInteriorSavedData.get(server).session(ref.owner());
        return s!=null&&s.getBoolean("shared")&&members(ref.owner(),s).stream().anyMatch(m->m.ref().equals(ref));
    }
    /** Invoked only after the native destruction receipt was durably confirmed.
     * Removes the obsolete visit reservation, never an entity or snapshot. */
    public static void confirmedDestruction(MinecraftServer server,ContractReference ref){
        if(!authorizes(server,ref))return;
        var store=NativeContractStore.get(server);var photo=store.photoClaim(ref);
        if(!ref.equals(store.releasedSlabReceipt(ref.maid()))&&(photo==null||photo.stage()==NativeContractStore.PhotoStage.PREPARED))return;
        var saved=ContractInteriorSavedData.get(server);var session=saved.session(ref.owner());var roster=members(ref.owner(),session);
        if(!roster.removeIf(m->m.ref().equals(ref)))return;
        roster(session,roster);saved.session(ref.owner(),session);server.overworld().getDataStorage().save();
        var level=server.getLevel(NativeInteriorService.DIMENSION);
        if(level!=null&&level.getEntity(ref.maid()) instanceof EntityMaid maid&&ref.owner().equals(maid.getOwnerUUID()))maid.getPersistentData().remove(MARKER);
    }
    public static boolean reserves(MinecraftServer server,ContractReference ref){
        if(server==null||!server.isSameThread()||ref==null)return false;
        var s=ContractInteriorSavedData.get(server).session(ref.owner());
        return s!=null&&s.getBoolean("shared")&&members(ref.owner(),s).stream().anyMatch(m->m.ref().maid().equals(ref.maid())&&m.ref().binding().equals(ref.binding()));
    }
    public static boolean resident(EntityMaid maid){
        if(!(maid.level() instanceof ServerLevel level)||!level.dimension().equals(NativeInteriorService.DIMENSION)||maid.getOwnerUUID()==null||!maid.getPersistentData().getBoolean(MARKER))return false;
        var ref=NativeContractStore.get(level.getServer()).liveReference(maid.getUUID());
        return ref!=null&&authorizes(level.getServer(),ref);
    }
    public static boolean active(ServerPlayer p){var s=ContractInteriorSavedData.get(p.getServer()).session(p.getUUID());return s!=null&&s.getBoolean("shared");}
    public static boolean ownsResident(ServerPlayer p,ContractReference ref){
        return ref!=null&&ref.owner().equals(p.getUUID())&&authorizes(p.getServer(),ref);
    }
    private static boolean same(Member m,NativeChannelService.InteriorChannel c){
        var a=m.ref();var b=c.ref();
        return a.equals(b)&&m.origin().equals(c.origin());
    }
    static boolean protectedCarrier(ServerPlayer p,CompoundTag session,ItemStack stack){
        return members(p.getUUID(),session).stream().anyMatch(m->NativeChannelService.interiorChannels(stack).stream().anyMatch(c->same(m,c)));
    }
    private static boolean actual(ServerPlayer p,ItemStack stack){
        int count=0;for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i)==stack)count++;
        return count==1;
    }
    private static boolean exactPresent(ServerPlayer p,Located expected){
        if(!actual(p,expected.stack()))return false;
        var now=locate(p,expected.member());
        return now!=null&&now.stack()==expected.stack()&&now.member().equals(expected.member());
    }
    private static List<Located> scan(ServerPlayer p){
        var server=p.getServer();var result=new ArrayList<Located>();var seen=new HashSet<UUID>();
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var stack=p.getInventory().getItem(i);if(!NativeCarriers.formalWeapon(stack))continue;
            var refs=NativeChannelService.interiorChannels(stack);
            if(refs.isEmpty()){
                if(NativeChannelService.displayReference(stack)!=null||stack.has(PortDataTypes.CONTRACT_CHANNELS.get())||stack.has(PortDataTypes.CONTRACT_REFERENCE.get()))return null;
                continue;
            }
            for(var c:refs){
                if(!p.getUUID().equals(c.ref().owner()))continue;
                if(!seen.add(c.ref().maid())||!NativeChannelService.interiorAuthorized(server,p.getUUID(),stack,c.ref(),false))return null;
                for(var level:server.getAllLevels())if(level.getEntity(c.ref().maid())!=null)return null;
                if(result.size()>=MAX_MEMBERS)return null;
                result.add(new Located(stack,new Member(c.ref(),c.origin())));
            }
        }
        return result;
    }
    private static Located locate(ServerPlayer p,Member m){
        Located found=null;
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var stack=p.getInventory().getItem(i);
            if(!NativeCarriers.formalWeapon(stack))continue;
            for(var c:NativeChannelService.interiorChannels(stack)){
                if(!same(m,c))continue;
                if(found!=null)return null;
                found=new Located(stack,new Member(c.ref(),c.origin()));
            }
        }
        return found;
    }
    private static boolean checkpoint(ServerPlayer p,CompoundTag expected){
        var server=p.getServer();
        if(!server.saveEverything(true,true,true))return false;
        var stored=ContractInteriorSavedData.get(server).session(p.getUUID());
        if(!Objects.equals(stored,expected))return false;
        try{
            // The exact UUID file (or integrated host data) must also match
            // the live inventory before the native capture journal is marked.
            com.maidweapon.port.fox.challenge.BlackFoxPlayerCheckpoint.confirm(p);
            var store=NativeContractStore.get(server);var journal=NativeTransferJournal.get(server);
            for(var m:members(p.getUUID(),expected)){
                var v=store.inspect(m.ref().maid());
                if(v==null||v.phase()!=NativeContractStore.Phase.STORED||!m.ref().ticket().equals(v.ticket()))continue;
                for(var level:server.getAllLevels())if(level.getEntity(v.maid())!=null)return false;
                if(journal.currentIntents().contains(v.maid())&&!journal.markStoredAfterFlush(store,m.ref()))return false;
                if(!journal.permitsStored(store,m.ref()))return false;
            }
            return true;
        }catch(java.io.IOException|RuntimeException error){
            com.mojang.logging.LogUtils.getLogger().warn("Shared visit checkpoint retained for retry",error);return false;
        }
    }
    static boolean enter(ServerPlayer p,ContractInteriorTerrainTheme chosen){
        var server=p.getServer();var owner=p.getUUID();var saved=ContractInteriorSavedData.get(server);
        var level=server.getLevel(NativeInteriorService.DIMENSION);if(level==null)return NativeInteriorService.message(p,"unavailable");
        var prior=saved.session(owner);if(prior!=null&&!prior.getBoolean("shared"))return NativeInteriorService.message(p,"missing_contract");
        var plot=saved.allocateShared(owner);if(plot==null)return NativeInteriorService.message(p,"unavailable");
        var key=ContractInteriorSavedData.sharedKey(owner);var at=NativeInteriorService.origin(plot);
        if(prior!=null){
            var landing=landing(p,level,plot);if(landing==null)return NativeInteriorService.message(p,"unavailable");
            // Recovery visit, not a new deployment. No new snapshots or roster entries are created.
            var retry=NativeInteriorService.returnPoint(p,null);retry.putBoolean("shared",true);
            retry.put("members",prior.getList("members",Tag.TAG_COMPOUND).copy());saved.session(owner,retry);
            server.overworld().getDataStorage().save();
            p.teleportTo(level,landing.x,landing.y,landing.z,p.getYRot(),p.getXRot());p.fallDistance=0;
            if(!NativeInteriorService.inside(p)){saved.session(owner,prior);return NativeInteriorService.message(p,"unavailable");}
            return NativeInteriorService.message(p,"shared_retry",true);
        }
        var captured=scan(p);if(captured==null)return NativeInteriorService.message(p,"recall_first");
        if(!plot.hasTerrainTheme()){
            if(chosen==null){NativeInteriorService.prompt(p);return true;}
            if(!saved.chooseTerrain(key,chosen.id()))return NativeInteriorService.message(p,"unavailable");
        }
        ContractInteriorTerrainBuilder.ensureGenerated(level,at,new ContractInteriorProfile(5,1),saved,key);
        level.getChunkAt(at);
        var landing=landing(p,level,plot);if(landing==null)return NativeInteriorService.message(p,"unavailable");
        // Revalidate after potentially expensive terrain generation.
        var current=scan(p);if(current==null||!sameScan(captured,current))return NativeInteriorService.message(p,"recall_first");
        for(var entry:current)if(entry.stack().has(PortDataTypes.CONTRACT_REFERENCE.get())&&!NativeChannelService.convertExternal(server,owner,entry.stack()))return NativeInteriorService.message(p,"unavailable");
        var session=NativeInteriorService.returnPoint(p,null);session.putBoolean("shared",true);roster(session,current.stream().map(Located::member).toList());
        saved.session(owner,session);
        if(!checkpoint(p,session))return NativeInteriorService.message(p,"unavailable");
        NativeInteriorService.transition(owner,true);
        try{
            p.teleportTo(level,landing.x,landing.y,landing.z,p.getYRot(),p.getXRot());p.fallDistance=0;
            if(!NativeInteriorService.inside(p)){saved.session(owner,null);return NativeInteriorService.message(p,"unavailable");}
            int i=0;
            for(var entry:current){
                var m=entry.member();int n=i++;
                var point=n<81?at.offset(3+(n%9)*3,1,3+((n/9)%9)*3):at.offset(-42+(n%29)*3,1,-42+((n/29)%29)*3);level.getChunkAt(point);
                var live=PortContractLifecycleTrial.manifestShared(level,Vec3.atBottomCenterOf(point),owner,entry.stack(),maid->{
                    maid.setHomeModeEnable(false);maid.setOrderedToSit(false);maid.getPersistentData().putBoolean(MARKER,true);
                    // Existing placement safety helper works per-resident; use local conservative search.
                    safePlace(maid,level,point,plot);
                },m.ref(),()->exactPresent(p,entry));
                if(live==null){NativeInteriorService.message(p,"maid_restore_failed");return false;}
                NativeContractStore.get(server).resident(m.ref(),true);
            }
            p.getInventory().setChanged();
            if(!checkpoint(p,session))return NativeInteriorService.message(p,"unavailable");
            return NativeInteriorService.message(p,"entered",true);
        }finally{NativeInteriorService.transition(owner,false);}
    }
    private static Vec3 landing(ServerPlayer p,ServerLevel level,ContractInteriorSavedData.Plot plot){
        var at=NativeInteriorService.origin(plot);
        for(int d:new int[]{0,4,8,12,16})for(int dx:new int[]{0,d,-d})for(int dz:new int[]{0,d,-d}){
            var found=NativeInteriorService.recoveryLanding(p,level,plot,at.offset(dx,1,dz));
            if(found!=null)return found;
        }
        return null;
    }
    private static boolean sameScan(List<Located> a,List<Located> b){
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++)if(a.get(i).stack()!=b.get(i).stack()||!a.get(i).member().equals(b.get(i).member()))return false;
        return true;
    }
    private static void safePlace(EntityMaid maid,ServerLevel level,BlockPos point,ContractInteriorSavedData.Plot plot){safePlace(maid,level,point,plot,true);}
    private static void safePlace(EntityMaid maid,ServerLevel level,BlockPos point,ContractInteriorSavedData.Plot plot,boolean allowLoad){
        for(int dy:new int[]{0,1,-1,2,-2,3,-3,4,-4})for(int dx:new int[]{0,1,-1,2,-2})for(int dz:new int[]{0,1,-1,2,-2}){
            var pos=point.offset(dx,dy,dz);if(!NativeInteriorService.nearPlot(pos,plot))continue;
            if(!allowLoad&&!level.hasChunkAt(pos))continue;
            if(allowLoad)level.getChunkAt(pos);maid.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
            if(level.noCollision(maid)&&level.getFluidState(pos).isEmpty()&&!level.getBlockState(pos.below()).getCollisionShape(level,pos.below()).isEmpty())return;
        }
        throw new IllegalStateException("No safe shared interior resident placement");
    }
    /** Re-capture actual leases only; completed prefixes remain valid across retries/restarts. */
    static boolean recall(ServerPlayer p,CompoundTag session){
        var server=p.getServer();var owner=p.getUUID();var store=NativeContractStore.get(server);
        var plot=ContractInteriorSavedData.get(server).find(ContractInteriorSavedData.sharedKey(owner));if(plot==null)return false;
        boolean ok=true;var current=members(owner,session);
        for(int index=0;index<current.size();index++){
            var m=current.get(index);
            // Proven destructive revocation: leave the unbound native maid where she is, never create a copy.
            if(m.ref().equals(store.releasedSlabReceipt(m.ref().maid()))){
                var level=server.getLevel(NativeInteriorService.DIMENSION);
                if(level!=null&&level.getEntity(m.ref().maid()) instanceof EntityMaid maid&&owner.equals(maid.getOwnerUUID()))maid.getPersistentData().remove(MARKER);
                continue;
            }
            var located=locate(p,m);
            if(located==null){
                var view=store.inspect(m.ref().maid());
                if(view!=null&&view.phase()==NativeContractStore.Phase.STORED&&owner.equals(view.owner())&&m.ref().binding().equals(view.binding())&&m.ref().ticket().equals(view.ticket())){
                    var photo=store.photoClaim(new ContractReference(view.maid(),owner,view.binding(),view.ticket()));
                    if(photo!=null&&photo.stage()!=NativeContractStore.PhotoStage.PREPARED)continue;
                }
                ok=false;continue;
            }
            var ref=located.member().ref();
            if(NativeChannelService.interiorAuthorized(server,owner,located.stack(),ref,false))continue;
            if(!m.ref().equals(ref)||!NativeChannelService.interiorAuthorized(server,owner,located.stack(),ref,true)){ok=false;continue;}
            var maid=NativeChannelService.findLive(server,owner,ref);
            if(maid==null||!maid.level().dimension().equals(NativeInteriorService.DIMENSION)||!NativeInteriorService.nearPlot(maid.blockPosition(),plot)||!maid.getPersistentData().getBoolean(MARKER)){ok=false;continue;}
            var next=captureOne(p,maid,located);
            if(next==null){ok=false;continue;}
            current.set(index,next);
            roster(session,current);ContractInteriorSavedData.get(server).session(owner,session);
        }
        p.getInventory().setChanged();
        return checkpoint(p,session)&&ok;
    }
    private static Member captureOne(ServerPlayer p,EntityMaid maid,Located located){
        var owner=p.getUUID();var server=p.getServer();var ref=located.member().ref();
        boolean wasSit=maid.isOrderedToSit(),wasHome=maid.isHomeModeEnable();
        if(maid.isSleeping())maid.stopSleeping();if(maid.isPassenger())maid.stopRiding();
        maid.setOrderedToSit(false);maid.setHomeModeEnable(false);maid.getPersistentData().remove(MARKER);
        if(!PortContractLifecycleTrial.captureShared((ServerLevel)maid.level(),maid,owner,p.getScoreboardName(),located.stack(),ref,()->exactPresent(p,located))){
            if(!maid.isRemoved()){maid.getPersistentData().putBoolean(MARKER,true);maid.setOrderedToSit(wasSit);maid.setHomeModeEnable(wasHome);}
            return null;
        }
        var next=NativeChannelService.interiorChannels(located.stack()).stream()
            .filter(q->q.ref().maid().equals(ref.maid())&&q.ref().binding().equals(ref.binding())&&q.ref().owner().equals(owner)&&q.origin().equals(located.member().origin())).findFirst().orElse(null);
        if(next==null||!NativeChannelService.interiorAuthorized(server,owner,located.stack(),next.ref(),false))return null;
        return new Member(next.ref(),next.origin());
    }
    /** Follow native lethal recall semantics without selecting the wrong channel. */
    public static boolean rescue(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event,ServerPlayer p){
        if(!(event.getEntity() instanceof EntityMaid maid)||!resident(maid)||!p.getUUID().equals(maid.getOwnerUUID()))return false;
        var server=p.getServer();var saved=ContractInteriorSavedData.get(server);var session=saved.session(p.getUUID());
        var list=members(p.getUUID(),session);
        for(int i=0;i<list.size();i++){
            var member=list.get(i);if(!member.ref().maid().equals(maid.getUUID()))continue;
            var found=locate(p,member);
            if(found==null||!NativeChannelService.interiorAuthorized(server,p.getUUID(),found.stack(),member.ref(),true))return false;
            var prior=maid.getHealth();var absorption=maid.getAbsorptionAmount();
            maid.setHealth(1);maid.setAbsorptionAmount(0);
            var next=captureOne(p,maid,found);
            if(next==null){if(!maid.isRemoved()){maid.setHealth(prior);maid.setAbsorptionAmount(absorption);}return false;}
            list.set(i,next);roster(session,list);saved.session(p.getUUID(),session);p.getInventory().setChanged();event.setNewDamage(0);return true;
        }
        return false;
    }
    public static void travel(net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event){
        if(event.getEntity() instanceof EntityMaid maid&&resident(maid))event.setCanceled(true);
    }
    public static void tickResident(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event){
        if(!(event.getEntity() instanceof EntityMaid maid)||!maid.getPersistentData().getBoolean(MARKER)||!(maid.level() instanceof ServerLevel level)||!resident(maid))return;
        var plot=ContractInteriorSavedData.get(level.getServer()).find(ContractInteriorSavedData.sharedKey(maid.getOwnerUUID()));
        if(plot==null)return;
        if(!NativeInteriorService.nearPlot(maid.blockPosition(),plot)||maid.getY()<20){
            try{safePlace(maid,level,NativeInteriorService.origin(plot).offset(3,1,3),plot,false);maid.fallDistance=0;maid.setDeltaMovement(Vec3.ZERO);}
            catch(IllegalStateException unsafe){maid.setOrderedToSit(true);}
        }
    }
    private NativeSharedInterior(){}
}
