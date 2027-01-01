package com.maidweapon.port.mastery;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.network.NativeContractTooltipNetwork;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Disposable native game parity fixture: actual player attacks, mode change,
 * authority and tooltip snapshot, optional native SlashBlade counters. */
public final class NativeCreativeMasteryVerification {
    public static int run(ServerLevel level){
        try{
            for(var mode:new GameType[]{GameType.SURVIVAL,GameType.CREATIVE}){
                runMode(level,mode,false);
            }
            if(com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded())
                for(var mode:new GameType[]{GameType.SURVIVAL,GameType.CREATIVE})runMode(level,mode,true);
            if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()
                    && com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded())
                com.maidweapon.port.fox.shrine.NativeShrineVerification.verifyClosed(level);
            verifyPush(level);
            LogUtils.getLogger().info("NATIVE_CREATIVE_MASTERY_PARITY_PASS");
            return 1;
        }catch(Throwable failure){
            LogUtils.getLogger().error("NATIVE_CREATIVE_MASTERY_PARITY_FAIL",failure);return 0;
        }
    }

    private static void runMode(ServerLevel level,GameType mode,boolean slash) throws Exception {
        var pos=level.getSharedSpawnPos().offset(0,80,0);
        level.getChunkAt(pos);
        var owner=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MasteryMode"));
        owner.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        level.addNewPlayer(owner);
        var stranger=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MasteryOther"));
        try{
            owner.setGameMode(mode);
            require(owner.gameMode.getGameModeForPlayer()==mode&&owner.isCreative()==(mode==GameType.CREATIVE),"actual game mode "+mode);
            var maid=new EntityMaid(level);maid.setOwnerUUID(owner.getUUID());maid.setPos(owner.position().add(1,0,0));
            require(level.addFreshEntity(maid),"publish exact maid");
            var blade=slash?SlashFixture.blank():new ItemStack(NativeContent.SWORD.get());
            if(slash){
                var slab=BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")).getDefaultInstance();
                owner.setItemInHand(InteractionHand.MAIN_HAND,slab);
                NeoForge.EVENT_BUS.post(new InteractMaidEvent(owner,maid,slab));
                require(maid.isRemoved()&&NativeSoulSlabService.importInto(owner,blade,owner.getMainHandItem()),"optional native binding");
            }else require(PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"MasteryMode",blade),"dedicated native binding");
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            var server=level.getServer();var data=NativeMasteryData.get(server);
            var ref=NativeChannelService.selected(server,owner.getUUID(),blade);
            require(ref!=null,"exact sealed reference");
            require(data.read(owner.getUUID()).level()==1,"fresh level");
            if(mode==GameType.CREATIVE){
                // Creative packets recreate ItemStack instances. Only the
                // server ledger may decide if their embedded ticket is current.
                var invalid=new com.maidweapon.port.storage.ContractReference(ref.maid(),ref.owner(),ref.binding(),UUID.randomUUID());
                var forged=blade.copy();
                forged.set(com.maidweapon.port.init.PortDataTypes.CONTRACT_REFERENCE.get(),invalid);
                creativeSlot(owner,forged);
                require(NativeContractTooltipNetwork.findView(owner,invalid.ticket())==null
                        &&NativeChannelService.selected(server,owner.getUUID(),owner.getMainHandItem())==null,
                        "actual creative slot packet forged reference denied for tooltip and combat");
                var forgedTarget=target(owner,EntityType.ZOMBIE);
                if(slash)SlashFixture.attack(owner);else owner.attack(forgedTarget);
                require(forgedTarget.isDeadOrDying()&&data.read(owner.getUUID()).totalKills()==0,
                        "fabricated creative carrier granted shared credit");
                forgedTarget.discard();
                creativeSlot(owner,blade.copy());
                require(owner.getMainHandItem()!=blade&&ref.equals(NativeChannelService.selected(server,owner.getUUID(),owner.getMainHandItem())),
                        "valid creative slot normalization must preserve current ledger authority");
                blade=owner.getMainHandItem();
                require(NativeContractTooltipNetwork.findView(owner,ref.ticket())!=null,"normalized actual slot resolves legitimate tooltip");
                LogUtils.getLogger().info("NATIVE_CREATIVE_SLOT_PARITY_PASS {}",slash?"slashblade":"dedicated");
            }
            var before=slash?SlashFixture.kills(blade):0;
            var first=target(owner,EntityType.ZOMBIE);
            if(slash)SlashFixture.attack(owner);else owner.attack(first);
            require(first.isDeadOrDying(),"actual weapon attack kills a zombie in "+mode+" / "+slash);
            require(data.read(owner.getUUID()).level()==2&&data.read(owner.getUUID()).totalKills()==1,
                    "sealed real melee growth "+mode+" / "+slash+" got "+data.read(owner.getUUID()));
            if(slash)require(SlashFixture.kills(blade)==before+1,"native SlashBlade kill counter did not advance");
            NativeCombatCredits.death(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(first,owner.damageSources().playerAttack(owner)));
            require(data.read(owner.getUUID()).totalKills()==1,"duplicate listener credit");
            first.discard();
            var view=NativeContractTooltipNetwork.findView(owner,ref.ticket());
            require(view!=null&&view.level()==2&&view.kills()==1,"tooltip request finds actual slot after kill");
            require(view.fox().kind()==com.maidweapon.port.network.ContractTooltipSnapshot.Kind.ORDINARY, "ordinary contract acquired special route");
            require(view.equals(NativeContractTooltipNetwork.describe(owner,blade.copy(),ref.ticket())),"tooltip snapshot from matching copy");
            var update=NativeContractTooltipNetwork.mastery(owner);
            require(update.owner().equals(owner.getUUID())&&update.level()==2&&update.kills()==1,"authored owner-only mastery update");
            require(NativeContractTooltipNetwork.describe(stranger,blade.copy(),ref.ticket())==null,"foreign tooltip identity denied");
            require(com.maidweapon.port.companion.NativeCompanionService.manifestRequested(owner,blade),"actual manifested contract "+mode);
            var living=NativeChannelService.selectedLive(server,owner.getUUID(),blade);
            require(living!=null,"authoritative manifested maid");
            var second=target(owner,EntityType.PILLAGER);
            if(slash)SlashFixture.attack(owner);else owner.attack(second);
            require(second.isDeadOrDying(),"actual weapon attack with manifested maid");
            require(data.read(owner.getUUID()).totalKills()==2&&data.read(owner.getUUID()).level()==3,"manifested melee growth");
            if(slash)require(SlashFixture.kills(blade)==before+2,"manifested physical SlashBlade counter");
            second.discard();
            view=NativeContractTooltipNetwork.findView(owner,ref.ticket());
            require(view!=null&&view.away()&&view.level()==3&&view.kills()==2,"manifested tooltip snapshot");
            require(NativeContractTooltipNetwork.mastery(owner).kills()==2,"owner mastery update follows manifested hit");
            owner.getInventory().setItem(1,blade);owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.TORCH));
            var unrelated=target(owner,EntityType.ZOMBIE);
            owner.attack(unrelated);
            require(unrelated.isDeadOrDying()&&data.read(owner.getUUID()).totalKills()==2,"unbound attack denied");
            unrelated.discard();
            var third=target(owner,EntityType.ZOMBIE);
            require(third.hurt(living.damageSources().mobAttack(living),1000)&&third.isDeadOrDying(),"native actual maid damage event");
            require(data.read(owner.getUUID()).totalKills()==3&&data.read(owner.getUUID()).level()==3,"maid kill with weapon in inventory");
            third.discard();
            owner.getInventory().setItem(1,ItemStack.EMPTY);owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            require(com.maidweapon.port.companion.NativeCompanionService.recallRequested(owner,blade,living),"actual recall");
            var newest=NativeChannelService.displayReference(blade);
            require(!ref.ticket().equals(newest.ticket())&&NativeContractTooltipNetwork.describe(owner,blade,ref.ticket())==null,"stale tooltip ticket denied");
            view=NativeContractTooltipNetwork.describe(owner,blade.copy(),newest.ticket());
            require(view!=null&&view.level()==3&&view.kills()==3,"rotated ticket sees shared mastery");
            require(NativeContractTooltipNetwork.mastery(owner).kills()==3&&NativeContractTooltipNetwork.mastery(owner).level()==3,"owner mastery update reflects maid kill");
            LogUtils.getLogger().info("NATIVE_CREATIVE_MASTERY_MODE_PASS {} {}: level=3, kills=3, original native counter={}",
                    mode.getName(),slash?"slashblade":"dedicated",slash?SlashFixture.kills(blade):-1);
        }finally {
            owner.getInventory().clearContent();level.removePlayerImmediately(owner,Entity.RemovalReason.DISCARDED);
        }
    }
    /** Actual server packet dispatch to a disposable ServerPlayer connection;
     * no network socket or graphical client is required to inspect the payload. */
    private static void verifyPush(ServerLevel level) throws Exception{
        var profile=new GameProfile(UUID.randomUUID(),"MasteryPush");
        var owner=new ServerPlayer(level.getServer(),level,profile,net.minecraft.server.level.ClientInformation.createDefault());
        var listener=new RecordingListener(owner);
        var pos=level.getSharedSpawnPos().offset(4,82,0);level.getChunkAt(pos);
        owner.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);level.addNewPlayer(owner);
        try{
            owner.setGameMode(GameType.CREATIVE);
            require(owner.isCreative(),"real ServerPlayer creative fixture");
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(owner));
            require(listener.mastery.size()==1&&listener.mastery.getFirst().owner().equals(owner.getUUID())
                    &&listener.mastery.getFirst().level()==1&&listener.mastery.getFirst().kills()==0,"login sends only own current mastery");
            NativeContractTooltipNetwork.syncMastery(owner);
            require(listener.mastery.size()==1,"unchanged periodic check does not resend");
            var maid=new EntityMaid(level);maid.setOwnerUUID(owner.getUUID());maid.setPos(owner.position().add(1,0,0));
            require(level.addFreshEntity(maid),"publish push fixture maid");
            var blade=new ItemStack(NativeContent.SWORD.get());
            require(PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"MasteryPush",blade),"bind push fixture sword");
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            var target=target(owner,EntityType.ZOMBIE);owner.attack(target);
            require(target.isDeadOrDying(),"real creative player attack");
            require(listener.mastery.size()==2&&listener.mastery.getLast().owner().equals(owner.getUUID())
                    &&listener.mastery.getLast().level()==2&&listener.mastery.getLast().kills()==1,"actual death dispatches immediate current S2C payload");
            NativeCombatCredits.death(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(target,owner.damageSources().playerAttack(owner)));
            require(listener.mastery.size()==2,"duplicate death doesn't push another reward");
            target.discard();
            var packet=listener.mastery.getLast();
            var bytes=io.netty.buffer.Unpooled.buffer();
            try{
                NativeContractTooltipNetwork.MasteryUpdate.CODEC.encode(bytes,packet);
                require(packet.equals(NativeContractTooltipNetwork.MasteryUpdate.CODEC.decode(bytes))&&!bytes.isReadable(),"actual dispatched payload codec");
            }finally{bytes.release();}
            var dispatcher=level.getServer().getCommands().getDispatcher();
            require(dispatcher.execute("maidweapon level 1",owner.createCommandSourceStack().withPermission(2).withSuppressedOutput())==1
                    &&listener.mastery.size()==3&&listener.mastery.getLast().level()==1&&listener.mastery.getLast().kills()==1,
                    "operator correction sends lowered level without losing kills");
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(owner));
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(owner));
            require(listener.mastery.size()==4&&listener.mastery.getLast().level()==1&&listener.mastery.getLast().kills()==1,"relogin pushes persisted snapshot");
            LogUtils.getLogger().info("NATIVE_CREATIVE_MASTERY_OWNER_PUSH_PASS: actual login, creative kill, duplicate denial, admin correction, relog; real server packet dispatcher");
        }finally{
            owner.getInventory().clearContent();level.removePlayerImmediately(owner,Entity.RemovalReason.DISCARDED);
        }
    }
    private static final class RecordingListener extends net.minecraft.server.network.ServerGamePacketListenerImpl {
        private final java.util.List<NativeContractTooltipNetwork.MasteryUpdate> mastery=new java.util.ArrayList<>();
        RecordingListener(ServerPlayer p){
            super(p.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),p,
                    net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false));
        }
        @Override public void send(net.minecraft.network.protocol.Packet<?> packet){
            if(mastery!=null&&packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket payload
                    &&payload.payload() instanceof NativeContractTooltipNetwork.MasteryUpdate update)mastery.add(update);
        }
        @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener){send(packet);}
    }

    private static void creativeSlot(ServerPlayer p,ItemStack replacement){
        // NeoForge FakePlayer's own network handler ignores this packet.
        // Invoke the actual vanilla ServerGamePacketListenerImpl on the
        // server thread with an unconnected disposable Connection instead.
        var old=p.connection;
        try{
            var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            var listener=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.getServer(),connection,p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false));
            listener.handleSetCreativeModeSlot(new net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket(36,replacement));
        }finally{p.connection=old;}
    }

    private static LivingEntity target(ServerPlayer owner,EntityType<? extends LivingEntity> type){
        var entity=type.create(owner.serverLevel());require(entity!=null,"target factory");
        entity.setNoGravity(true);
        if(entity instanceof net.minecraft.world.entity.Mob mob)mob.setNoAi(true);
        entity.moveTo(owner.getX(),owner.getY(),owner.getZ()+1,0,0);entity.setHealth(.01f);
        require(owner.serverLevel().addFreshEntity(entity),"publish attack target");
        return entity;
    }
    private static final class SlashFixture{
        static ItemStack blank(){return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("slashblade:slashblade")));}
        static int kills(ItemStack blade){return mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.getDataOrDefault(blade).killCount();}
        static void attack(ServerPlayer owner){
            var arc=mods.flammpfeil.slashblade.util.AttackManager.doSlash(owner,0f,true,false,100d);
            require(arc!=null,"native SlashBlade arc birth");
            arc.tickCount=2;arc.tick();arc.discard();
        }
    }
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException("Creative parity: "+message);}
    private NativeCreativeMasteryVerification(){}
}
