package com.maidweapon.port.interior;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.*;
import com.maidweapon.port.tlm.*;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

/** Disposable actual dimension transitions and multi-channel TLM entity publication. */
public final class NativeSharedInteriorVerification {
    private static final UUID OWNER=UUID.fromString("d86bbdf7-b861-47b7-a78e-6d05584f6071");
    private static io.netty.channel.embedded.EmbeddedChannel connect(ServerPlayer p){
        var conn=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(conn);
        net.neoforged.neoforge.network.registration.ChannelAttributes.setConnectionType(conn,net.neoforged.neoforge.network.connection.ConnectionType.OTHER);
        new FixtureListener(p,conn);return channel;
    }
    public static int run(ServerLevel level){
        var server=level.getServer();var at=level.getSharedSpawnPos().offset(0,4,0);level.getChunkAt(at);
        var p=new ServerPlayer(server,level,new GameProfile(OWNER,"SharedFixture"),ClientInformation.createDefault());
        var channel=connect(p);
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);level.addNewPlayer(p);
        try{
            var carrier=new ItemStack(NativeContent.SWORD.get());var second=new ItemStack(NativeContent.HEAVY.get());
            var ref=bind(p,carrier,7);var secondRef=bind(p,second,11);
            require(NativeChannelService.convertExternal(server,p.getUUID(),carrier),"convert main ordinary");
            var white=com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID;
            var grant=UUID.randomUUID();var binding=UUID.randomUUID();var op=UUID.randomUUID();
            var spiritId=NativeContractStore.intrinsicMaid(grant);
            var definition=new NativeIntrinsicSpirits.Definition(white,"Shared White Fixture",(player,stack)->false,
                m->{m.setExperience(17);m.getMaidInv().setStackInSlot(0,new ItemStack(Items.EMERALD,19));});
            var snapshot=NativeIntrinsicSpirits.snapshot(level,p.getUUID(),spiritId,binding,definition,carrier);
            var store=NativeContractStore.get(server);var spirit=store.beginIntrinsic(p.getUUID(),binding,grant,white,op,snapshot);
            NativeTransferJournal.get(server).writeIntent(spirit,op,NativeTransferJournal.Kind.CAPTURE,snapshot);store.completeCapture(spirit,op);
            carrier.set(PortDataTypes.CONTRACT_CHANNELS.get(),new ContractChannels(Optional.of(ref),List.of(new ContractChannels.Intrinsic(white,spirit)),Optional.of(white)));
            p.getInventory().setItem(4,carrier);p.getInventory().setItem(5,second);
            var key=new ItemStack(NativeContent.INTERIOR_KEY.get());p.setItemInHand(InteractionHand.MAIN_HAND,key);
            var saved=ContractInteriorSavedData.get(server);var legacy=saved.allocate(ref.binding(),p.getUUID(),ref.maid());
            require(saved.chooseTerrain(ref.binding().toString(),ContractInteriorTerrainTheme.PLAINS_GARDEN.id()),"legacy theme");
            var interior=server.getLevel(NativeInteriorService.DIMENSION);var legacyAt=NativeInteriorService.origin(legacy);
            ContractInteriorTerrainBuilder.ensureGenerated(interior,legacyAt,new ContractInteriorProfile(1,1),saved,ref.binding().toString());
            interior.setBlockAndUpdate(legacyAt.offset(7,5,0),Blocks.EMERALD_BLOCK.defaultBlockState());
            var shared=saved.allocateShared(p.getUUID());require(shared.index()!=legacy.index(),"global unique index");
            require(NativeChannelService.convertExternal(server,p.getUUID(),second),"convert second ordinary");
            var before=PortContractLifecycleTrial.manifest(level,at.offset(2,0,0),p.getUUID(),second);
            require(before!=null&&!NativeInteriorService.enter(p,ItemStack.EMPTY,ContractInteriorTerrainTheme.PLAINS_GARDEN)
                    &&!NativeInteriorService.inside(p),"already manifested carried maid denied");
            require(PortContractLifecycleTrial.capture(level,before,p.getUUID(),"SharedFixture",second),"recall before entry");
            secondRef=NativeChannelService.selected(server,p.getUUID(),second);
            var copied=carrier.copy();p.getInventory().setItem(6,copied);
            require(!NativeInteriorService.enter(p,ItemStack.EMPTY,ContractInteriorTerrainTheme.PLAINS_GARDEN)&&!NativeInteriorService.inside(p),"duplicate authority blocked");
            p.getInventory().setItem(6,ItemStack.EMPTY);
            var result=key.getItem().use(level,p,InteractionHand.MAIN_HAND);require(result.getResult().consumesAction()&&!NativeInteriorService.inside(p),"key first theme prompt");
            require(server.getCommands().getDispatcher().execute("contractinterior choose "+ContractInteriorTerrainTheme.PLAINS_GARDEN.id(),p.createCommandSourceStack())==1&&NativeInteriorService.inside(p),"actual shared theme command and entry");
            var plotLevel=p.serverLevel();var home=NativeInteriorService.origin(shared);
            require(shared.generatedStage()==5&&saved.find(ref.binding().toString()).index()==legacy.index(),"fixed size and existing legacy identity");
            require(NativeInteriorService.protectedCarrier(p,carrier)&&NativeInteriorService.protectedCarrier(p,second),"toss protection covers all members");
            // Chunk entity storage can queue visibility. Verify exact live leases now,
            // then allow native lookup when the owning player tick receives chunk updates.
            require(store.matchesLiveLease(ref)&&store.matchesLiveLease(spirit)&&store.matchesLiveLease(secondRef),"simultaneous exact native channel leases");
            require(carrier.get(PortDataTypes.CONTRACT_CHANNELS.get()).selectedIntrinsic().equals(Optional.of(white)),"original channel selection preserved");
            // Player tracked chunk manager can lag first dimension transition. Schedule
            // continuation instead of mistaking absence for a restored or lost entity.
            CONTINUATIONS.put(server,new Pending(p,channel,carrier,second,ref,spirit,secondRef,home,plotLevel.getGameTime()+200,0));
            return 1;
        }catch(Throwable failure){LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL",failure);channel.finishAndReleaseAll();return 0;}
    }
    private record Pending(ServerPlayer p,io.netty.channel.embedded.EmbeddedChannel channel,ItemStack carrier,ItemStack second,ContractReference ref,ContractReference spirit,ContractReference secondRef,BlockPos home,long deadline,int stage){}
    private static final Map<net.minecraft.server.MinecraftServer,Pending> CONTINUATIONS=new WeakHashMap<>();
    public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        var s=e.getServer();var f=CONTINUATIONS.get(s);if(f==null)return;
        var p=f.p();var level=p.serverLevel();
        var a=NativeChannelService.findLive(s,p.getUUID(),f.ref());var b=NativeChannelService.findLive(s,p.getUUID(),f.spirit());var c=NativeChannelService.findLive(s,p.getUUID(),f.secondRef());
        if(f.stage()==3){
            if(a!=null){CONTINUATIONS.remove(s);finishLegacy(f,a);}
            else if(level.getGameTime()>f.deadline()){CONTINUATIONS.remove(s);LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL: original private resident did not load");}
            return;
        }
        if(a==null||b==null||c==null){
            if(level.getGameTime()>f.deadline()){CONTINUATIONS.remove(s);LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL: exact loaded residents never became visible");}
            return;
        }
        CONTINUATIONS.remove(s);
        if(f.stage()!=0){finishRestart(f,a,b,c);return;}
        try{
            require(a.getMaidInv().getStackInSlot(0).getCount()==7&&b.getMaidInv().getStackInSlot(0).getCount()==19&&c.getMaidInv().getStackInSlot(0).getCount()==11,"all three real inventories");
            require(!a.isOrderedToSit()&&!b.isOrderedToSit()&&NativeSharedInterior.resident(a)&&NativeSharedInterior.resident(b),"free shared residents with lease policy");
            var hover=com.maidweapon.port.network.NativeContractTooltipNetwork.describe(p,f.carrier(),f.spirit().ticket());
            require(hover!=null&&hover.away()&&hover.ticket().equals(f.spirit().ticket()),"shared selected native tooltip still resolves on owner hover");
            a.getMaidInv().setStackInSlot(0,new ItemStack(Items.DIAMOND,23));
            var edit=f.home().offset(7,5,0);level.setBlockAndUpdate(edit,Blocks.DIAMOND_BLOCK.defaultBlockState());
            p.getInventory().setItem(5,ItemStack.EMPTY);
            require(!NativeInteriorService.exit(p)&&NativeInteriorService.inside(p),"missing original carrier holds visit");
            require(level.getEntity(f.secondRef().maid())==c&&!c.isRemoved(),"missing carrier retained actual live maid");
            var emptySlab=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("touhou_little_maid:smart_slab_empty")).getDefaultInstance();
            require(!com.maidweapon.port.fox.shrine.NativeWhiteFoxTransfer.canExtract(p,f.carrier(),emptySlab),"partial shared return holds original White Fox carrier against transfer");
            p.getInventory().setItem(5,f.second());
            require(NativeInteriorService.exit(p)&&!NativeInteriorService.inside(p),"retry exit recaptures exact original channels");
            var channels=f.carrier().get(PortDataTypes.CONTRACT_CHANNELS.get());
            require(channels.selectedIntrinsic().equals(Optional.of(com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID)),"selection preserved on exit");
            require(com.maidweapon.port.fox.shrine.NativeWhiteFoxTransfer.canExtract(p,f.carrier(),emptySlab),"ordinary White Fox transfer authority restored after shared exit");
            require(channels.external().orElseThrow().maid().equals(f.ref().maid())&&channels.selected().orElseThrow().maid().equals(f.spirit().maid())&&!channels.external().orElseThrow().ticket().equals(f.ref().ticket())&&!channels.selected().orElseThrow().ticket().equals(f.spirit().ticket()),"exact identities and rotated per-channel tickets");
            require(level.getEntity(f.ref().maid())==null&&level.getEntity(f.spirit().maid())==null&&level.getEntity(f.secondRef().maid())==null,"no live duplicate after exit");
            var stored=NativeContractStore.get(s).readStored(channels.external().orElseThrow());
            require(stored!=null&&NativeChannelService.selected(s,p.getUUID(),f.second())!=null&&NativeChannelService.selected(s,p.getUUID(),f.carrier())!=null,"authoritative sealed channels return");
            var reread=TlmNativeTransformBridge.prepareManifestCandidate(level,f.carrier().copy(),stored,p.getUUID(),f.ref().maid());
            require(reread.getMaidInv().getStackInSlot(0).getCount()==23&&reread.getUUID().equals(f.ref().maid()),"actual edited inventory persisted");
            var saved=ContractInteriorSavedData.get(s);var loaded=ContractInteriorSavedData.load(saved.save(new CompoundTag(),s.registryAccess()),s.registryAccess());
            require(loaded.find(ContractInteriorSavedData.sharedKey(p.getUUID())).generatedStage()==5&&loaded.find(f.ref().binding().toString())!=null,"schema roundtrip retains both plot types");
            require(level.getBlockState(edit).is(Blocks.DIAMOND_BLOCK),"no edits erased");
            // Re-enter the same plot and checkpoint its ACTUAL live leases and
            // player inventory; clean server restart emulates an interrupted
            // shared visit without the normal online logout callback.
            require(NativeInteriorService.enter(p,ItemStack.EMPTY,null)&&NativeInteriorService.inside(p),"re-enter before restart");
            com.maidweapon.port.fox.challenge.BlackFoxPlayerCheckpoint.confirm(p);
            require(s.saveEverything(true,true,true),"flush live world before restart");
            LogUtils.getLogger().info("NATIVE_SHARED_INTERIOR_PASS: actual key, theme, legacy allocation, duplicate negative, two weapons/three concurrent native maids, original channel selection, partial exit retry, exact data, persistent plot codec; actual live visit checkpointed for restart");
        }catch(Throwable failure){LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL",failure);}
        finally{p.getInventory().clearContent();p.serverLevel().removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);f.channel().finishAndReleaseAll();}
    }
    public static int restart(ServerLevel overworld){
        try{
            var server=overworld.getServer();var level=server.getLevel(NativeInteriorService.DIMENSION);
            var saved=ContractInteriorSavedData.get(server);
            var home=NativeInteriorService.origin(Objects.requireNonNull(saved.find(ContractInteriorSavedData.sharedKey(OWNER))));
            require(saved.session(OWNER)!=null&&saved.session(OWNER).getBoolean("shared"),"shared visit file persisted");
            var p=new ServerPlayer(server,level,new GameProfile(OWNER,"SharedFixture"),ClientInformation.createDefault());
            var channel=connect(p);
            var file=server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(OWNER+".dat");
            p.load(net.minecraft.nbt.NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(32L*1024*1024)));
            level.getChunkAt(home);level.addNewPlayer(p);
            var carrier=p.getInventory().getItem(4);var second=p.getInventory().getItem(5);
            var channels=carrier.get(PortDataTypes.CONTRACT_CHANNELS.get());
            var ref=channels.external().orElseThrow();var spirit=channels.selected().orElseThrow();var secondRef=NativeChannelService.displayReference(second);
            require(NativeContractStore.get(server).matchesLiveLease(ref)&&NativeContractStore.get(server).matchesLiveLease(spirit)&&NativeContractStore.get(server).matchesLiveLease(secondRef),"actual native lease ledger after restart");
            require(level.getBlockState(home.offset(7,5,0)).is(Blocks.DIAMOND_BLOCK)&&saved.find(ref.binding().toString())!=null,"legacy plot and edited shared building after restart");
            CONTINUATIONS.put(server,new Pending(p,channel,carrier,second,ref,spirit,secondRef,home,level.getGameTime()+300,1));
            return 1;
        }catch(Throwable failure){LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL",failure);return 0;}
    }
    private static void finishRestart(Pending f,EntityMaid a,EntityMaid b,EntityMaid c){
        var p=f.p();var s=p.getServer();var level=p.serverLevel();boolean handoff=false;
        try{
            require(a.getMaidInv().getStackInSlot(0).getCount()==23&&b.getMaidInv().getStackInSlot(0).getCount()==19&&c.getMaidInv().getStackInSlot(0).getCount()==11,"all actual resident inventories after checkpoint");
            if(f.stage()==2){
                require(NativeInteriorService.exit(p)&&!NativeInteriorService.inside(p),"post-death reentry final exit");
                require(level.getEntity(f.ref().maid())==null&&level.getEntity(f.spirit().maid())==null&&level.getEntity(f.secondRef().maid())==null,"after death/re-entry no duplicate live entities");
                var saved=ContractInteriorSavedData.get(s);
                require(saved.session(OWNER)==null,"visit released");
                require(NativeChannelService.select(s,OWNER,f.carrier(),Optional.empty()),"select original private external channel");
                var ref=NativeChannelService.displayReference(f.carrier());
                var channels=f.carrier().get(PortDataTypes.CONTRACT_CHANNELS.get());
                var legacy=saved.find(ref.binding().toString());var legacyAt=NativeInteriorService.origin(legacy);
                p.getInventory().setItem(4,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,f.carrier());
                require(NativeInteriorService.enter(p,f.carrier(),null)&&NativeInteriorService.inside(p),"key plus weapon opens original private home");
                require(ref.binding().toString().equals(NativeInteriorService.activeOwnedBinding(p))
                    &&legacy.index()!=saved.find(ContractInteriorSavedData.sharedKey(OWNER)).index(),"legacy exact namespace and owner");
                require(level.getBlockState(legacyAt.offset(7,5,0)).is(Blocks.EMERALD_BLOCK)&&level.getBlockState(f.home().offset(7,5,0)).is(Blocks.DIAMOND_BLOCK),"both prior builds intact");
                CONTINUATIONS.put(s,new Pending(p,f.channel(),f.carrier(),f.second(),ref,channels.intrinsic().getFirst().reference(),NativeChannelService.displayReference(f.second()),f.home(),level.getGameTime()+300,3));
                handoff=true;return;
            }
            var keep=level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);boolean old=keep.get();
            try{
                keep.set(false,s);p.setHealth(0);p.die(p.damageSources().genericKill());
            }finally{keep.set(old,s);}
            require(ContractInteriorSavedData.get(s).session(OWNER)==null,"actual death recaptured all shared leases");
            require(level.getEntity(f.ref().maid())==null&&level.getEntity(f.spirit().maid())==null&&level.getEntity(f.secondRef().maid())==null,"no live entity left by recapture-before-drop");
            var receipts=p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
                .getCompound(NativeInteriorDeathRecovery.KEY).getList("receipts",net.minecraft.nbt.Tag.TAG_COMPOUND);
            require(receipts.size()==1,"actual death produced one owner receipt");
            var receipt=receipts.getCompound(0).getUUID("id");var overworld=s.overworld();
            var respawn=new ServerPlayer(s,overworld,p.getGameProfile(),ClientInformation.createDefault());var channel=connect(respawn);
            respawn.restoreFrom(p,false);respawn.setHealth(20);
            var at=overworld.getSharedSpawnPos().offset(0,4,0);overworld.getChunkAt(at);
            respawn.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);overworld.addNewPlayer(respawn);
            var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");field.setAccessible(true);
            @SuppressWarnings("unchecked") var map=(Map<UUID,ServerPlayer>)field.get(s.getPlayerList());
            require(map.putIfAbsent(OWNER,respawn)==null,"disposable reclaim authority");
            try{
                require(s.getCommands().getDispatcher().execute("contractinterior reclaim "+receipt,respawn.createCommandSourceStack())==1,"actual owner reclaim command");
                require(!NativeInteriorDeathRecovery.reclaim(respawn,receipt),"duplicate receipt denied");
            }finally{map.remove(OWNER);}
            ItemStack carrier=ItemStack.EMPTY,second=ItemStack.EMPTY,key=ItemStack.EMPTY;
            for(int i=0;i<36;i++){var stack=respawn.getInventory().getItem(i);
                if(stack.is(NativeContent.SWORD.get()))carrier=stack;
                if(stack.is(NativeContent.HEAVY.get()))second=stack;
                if(stack.is(NativeContent.INTERIOR_KEY.get()))key=stack;}
            require(!carrier.isEmpty()&&!second.isEmpty()&&!key.isEmpty(),"all original item types restored");
            var channels=carrier.get(PortDataTypes.CONTRACT_CHANNELS.get());
            var ref=channels.external().orElseThrow();var spirit=channels.selected().orElseThrow();var secondRef=NativeChannelService.displayReference(second);
            require(ref.maid().equals(f.ref().maid())&&spirit.maid().equals(f.spirit().maid())&&secondRef.maid().equals(f.secondRef().maid())
                &&!ref.ticket().equals(f.ref().ticket())&&!spirit.ticket().equals(f.spirit().ticket())&&!secondRef.ticket().equals(f.secondRef().ticket()),"native recapture before drop rotated exactly the original identities");
            // Rearrange the recovered real stacks; no copies or reconstructed carriers.
            respawn.getInventory().clearContent();respawn.getInventory().setItem(4,carrier);respawn.getInventory().setItem(5,second);respawn.setItemInHand(InteractionHand.MAIN_HAND,key);
            require(NativeInteriorService.enter(respawn,ItemStack.EMPTY,null)&&NativeInteriorService.inside(respawn),"actual respawn re-entry");
            require(respawn.serverLevel().getBlockState(f.home().offset(7,5,0)).is(Blocks.DIAMOND_BLOCK),"edited building survived death and reentry");
            CONTINUATIONS.put(s,new Pending(respawn,channel,carrier,second,ref,spirit,secondRef,f.home(),level.getGameTime()+300,2));
        }catch(Throwable failure){LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL",failure);}
        finally{if(!handoff){p.getInventory().clearContent();p.serverLevel().removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);f.channel().finishAndReleaseAll();}}
    }
    private static void finishLegacy(Pending f,EntityMaid actual){
        var p=f.p();var s=p.getServer();var level=p.serverLevel();
        try{
            require(actual.getMaidInv().getStackInSlot(0).getCount()==23,"original private resident identity/data");
            require(level.getEntity(f.spirit().maid())==null&&level.getEntity(f.secondRef().maid())==null,"private visit did not deploy other channels");
            require(com.maidweapon.port.interior.home.ContractHomeRuntime.attached(p),"existing native individual home runtime attached");
            require(NativeInteriorService.exit(p)&&!NativeInteriorService.inside(p),"individual home native return");
            require(level.getEntity(f.ref().maid())==null&&NativeChannelService.selected(s,p.getUUID(),f.carrier())!=null,"private resident returned");
            LogUtils.getLogger().info("NATIVE_SHARED_INTERIOR_RESTART_DEATH_PASS: actual saved player and world restart; real ServerPlayer death recaptured all 3 channels; native final drops/reclaim, respawn re-entry/final return, exact original private home and native Home Life intact");
        }catch(Throwable failure){LogUtils.getLogger().error("NATIVE_SHARED_INTERIOR_FAIL",failure);}
        finally{p.getInventory().clearContent();p.serverLevel().removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);f.channel().finishAndReleaseAll();}
    }
    private static final class FixtureListener extends net.minecraft.server.network.ServerGamePacketListenerImpl{
        FixtureListener(ServerPlayer player,net.minecraft.network.Connection conn){
            super(player.getServer(),conn,player,net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false));
        }
        @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
        @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener){}
    }
    private static ContractReference bind(ServerPlayer p,ItemStack stack,int count){
        var level=p.serverLevel();var m=new EntityMaid(level);m.setOwnerUUID(p.getUUID());m.setPos(p.position().add(1,0,0));m.getMaidInv().setStackInSlot(0,new ItemStack(Items.DIAMOND,count));
        require(level.addFreshEntity(m)&&PortContractLifecycleTrial.capture(level,m,p.getUUID(),"SharedFixture",stack),"capture native fixture maid");
        return Objects.requireNonNull(NativeChannelService.selected(p.getServer(),p.getUUID(),stack));
    }
    private static void require(boolean result,String why){if(!result)throw new IllegalStateException(why);}
    private NativeSharedInteriorVerification(){}
}
