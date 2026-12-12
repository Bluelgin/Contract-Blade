package com.maidweapon.port.interior;

import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Disposable server fixture: real world blocks and native TLM entity, no fake teleport success. */
public final class NativeInteriorVerification {
    public static void run(ServerPlayer owner,ItemStack carrier){
        var server=owner.getServer();var level=server.getLevel(NativeInteriorService.DIMENSION);
        require(level!=null,"interior dimension missing");
        var ref=NativeChannelService.selected(server,owner.getUUID(),carrier);
        require(ref!=null,"fixture contract missing");
        var saved=ContractInteriorSavedData.get(server);
        var plot=saved.allocate(ref.binding(),owner.getUUID(),ref.maid());
        require(plot!=null&&saved.allocate(ref.binding(),UUID.randomUUID(),ref.maid())==null,"plot foreign authority");
        require(saved.chooseTerrain(ref.binding().toString(),ContractInteriorTerrainTheme.SAKURA_GARDEN.id()),"terrain choice");
        require(!saved.chooseTerrain(ref.binding().toString(),ContractInteriorTerrainTheme.HILL_GARDEN.id()),"terrain rewritten");
        var origin=NativeInteriorService.origin(plot);
        ContractInteriorTerrainBuilder.ensureGenerated(level,origin,new ContractInteriorProfile(1,1),saved,ref.binding().toString());
        require(plot.generatedStage()==1&&!level.isEmptyBlock(origin.below()),"first land stage");
        var edit=origin.offset(8,3,0);level.setBlockAndUpdate(edit,Blocks.DIAMOND_BLOCK.defaultBlockState());
        ContractInteriorTerrainBuilder.ensureGenerated(level,origin,new ContractInteriorProfile(2,1),saved,ref.binding().toString());
        require(plot.generatedStage()==2&&level.getBlockState(edit).is(Blocks.DIAMOND_BLOCK),"expansion erased building");
        require(saved.allocate(UUID.randomUUID(),owner.getUUID(),UUID.randomUUID()).index()!=plot.index(),"overlapping plots");
        var restored=ContractInteriorSavedData.load(saved.save(new CompoundTag(),level.registryAccess()),level.registryAccess()).find(ref.binding().toString());
        require(restored!=null&&restored.index()==plot.index()&&restored.generatedStage()==2&&restored.terrainTheme().equals(plot.terrainTheme())&&restored.terrainSeed()==plot.terrainSeed(),"native saved data roundtrip");
        long balance=NativeResonanceService.currentStored(server,owner.getUUID(),carrier);
        if(carrier.has(com.maidweapon.port.init.PortDataTypes.CONTRACT_REFERENCE.get()))require(NativeChannelService.convertExternal(server,owner.getUUID(),carrier),"channel conversion");
        level.getChunkAt(origin);
        var destination=Vec3.atBottomCenterOf(origin.above());
        var maid=PortContractLifecycleTrial.manifest(level,destination,owner.getUUID(),carrier,m->ContractResidentPositionService.restore(m,plot));
        require(maid!=null&&maid.getUUID().equals(ref.maid())&&level.getEntity(ref.maid())==maid,"resident publication");
        require(maid.getMaidInv().getStackInSlot(0).getCount()==19&&maid.getExperience()==47,"resident data loss");
        var visitor=new net.neoforged.neoforge.common.util.FakePlayer(level,owner.getGameProfile());
        var visit=new CompoundTag();
        visit.putUUID("binding",ref.binding()); visit.putUUID("maid",ref.maid());
        saved.session(visitor.getUUID(),visit);
        var previousTask=maid.getTask().getUid();
        var previousSchedule=maid.getSchedule();
        boolean wasSitting=maid.isOrderedToSit(),wasHome=maid.isHomeModeEnable();
        try {
            com.maidweapon.port.interior.home.ContractHomeRuntime.start(visitor,ref.binding().toString(),maid,saved,plot,true);
            require(com.maidweapon.port.interior.home.ContractHomeRuntime.attached(visitor)
                    && maid.isHomeModeEnable() && !maid.isOrderedToSit(),"native home scope");
            com.maidweapon.port.interior.home.ContractInteriorGuideService.give(visitor,saved,plot);
            com.maidweapon.port.interior.home.ContractInteriorGuideService.give(visitor,saved,plot);
            require(visitor.getInventory().items.stream().filter(s->s.is(net.minecraft.world.item.Items.WRITTEN_BOOK)).count()==1,
                    "personal letter delivered once");
        } finally {
            saved.session(visitor.getUUID(),null);
            require(com.maidweapon.port.interior.home.ContractHomeRuntime.stop(visitor),"stop native home");
        }
        require(com.maidweapon.port.interior.home.ContractHomeRuntime.prepareCapture(maid)
                && wasHome==maid.isHomeModeEnable() && wasSitting==maid.isOrderedToSit()
                && previousTask.equals(maid.getTask().getUid()) && previousSchedule==maid.getSchedule(),"home settings restored");
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_HOME_PASS: original schedule, task, home and sitting restored; single letter");
        ContractResidentPositionService.remember(maid);
        require(plot.home().hasResidentPosition&&plot.home().positionMaidId.equals(maid.getStringUUID()),"position checkpoint");
        require(PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),owner.getScoreboardName(),carrier),"resident capture");
        require(level.getEntity(ref.maid())==null&&NativeResonanceService.currentStored(server,owner.getUUID(),carrier)==balance,"return duplicated entity or changed pool");
        var next=NativeChannelService.selected(server,owner.getUUID(),carrier);
        require(next!=null&&next.binding().equals(ref.binding())&&next.maid().equals(ref.maid()),"return identity changed");
        // A block-loaded chunk outside player tracking can accept an entity before
        // ServerLevel#getEntity can see its UUID. Reproduce the exact publication
        // boundary independently of client timing or teleport-ticket processing.
        var unseen = origin.offset(1024 + 8, 16, 8);
        level.getChunkAt(unseen);
        var reentered = PortContractLifecycleTrial.manifest(level, unseen, owner.getUUID(), carrier);
        require(reentered != null && reentered.isAddedToLevel()
                && level.getEntity(ref.maid()) == null, "accepted publication before UUID visibility");
        var store = com.maidweapon.port.storage.NativeContractStore.get(server);
        require(store.matchesLiveLease(next) && NativeChannelService.selected(server,owner.getUUID(),carrier)==null,
                "untracked publication must commit live lease, not remain pending");
        require(reentered.getUUID().equals(ref.maid()) && reentered.getMaidInv().getStackInSlot(0).getCount()==19,
                "untracked publication changed resident data");
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_INTERIOR_PASS: owner plot, immutable theme, real terrain expansion, building preservation, codec, resident placement, checkpoint exact native return, and manifestation before UUID visibility");
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException("Native interior fixture: "+message);}
    private NativeInteriorVerification(){}
}
