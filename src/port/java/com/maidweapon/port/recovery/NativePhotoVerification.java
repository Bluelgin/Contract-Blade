package com.maidweapon.port.recovery;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Disposable server: real durability method, registered player command, save verification and real placement. */
public final class NativePhotoVerification {
    public static void run(ServerLevel level,BlockPos where){
        run(level,where,new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get()),"vanilla");
    }
    public static void run(ServerLevel level,BlockPos where,ItemStack sword,String profile){
        run(level,where,sword,profile,null);
    }
    public static void run(ServerLevel level,BlockPos where,ItemStack sword,String profile,
            net.minecraft.world.entity.decoration.ItemFrame stand){
        var owner=new NoticePlayer(level,new GameProfile(UUID.randomUUID(),"PhotoFixture"));
        var stranger=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"PhotoStranger"));
        level.getChunkAt(where);
        var maid=new EntityMaid(level);maid.moveTo(where,0,0);maid.setOwnerUUID(owner.getUUID());
        var id=maid.getUUID();
        maid.setExperience(23);maid.getMaidInv().setStackInSlot(0,new ItemStack(Items.DIAMOND,12));
        require(level.addFreshEntity(maid),"publish fixture maid");
        if(profile.equals("slashblade")){
            var empty=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.parse("touhou_little_maid:smart_slab_empty")).getDefaultInstance();
            owner.setItemInHand(InteractionHand.MAIN_HAND,empty);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                    new com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent(owner,maid,empty));
            require(maid.isRemoved()&&NativeSoulSlabService.importInto(owner,sword,owner.getMainHandItem()),"bind actual SlashBlade through the native slab");
        }else require(PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"PhotoFixture",sword),"ordinary fixture bind");
        var srv=level.getServer();
        var ref=NativeChannelService.selected(srv,owner.getUUID(),sword);
        require(ref!=null,"bound sword reference");
        if(profile.equals("slashblade")&&stand!=null)sword=SlashStandFixture.run(srv,owner,sword,ref,stand);
        var obsolete=sword.copy();
        var oldChannels=sword.copy();
        require(NativeChannelService.convertExternal(srv,owner.getUUID(),oldChannels),"test former ordinary channel");
        if(profile.equals("vanilla"))require(NativeChannelService.convertExternal(srv,owner.getUUID(),sword),"actually break a single-channel contract");
        var store=NativeContractStore.get(srv);

        owner.setItemInHand(InteractionHand.MAIN_HAND,sword);
        sword.setDamageValue(sword.getMaxDamage()-2);
        sword.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(!sword.isEmpty()&&store.photoClaim(ref)==null,"nonterminal wear");
        owner.checkLoginNotice(ref.ticket(),false);
        sword.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(sword.isEmpty()&&store.photoClaim(ref)!=null
                &&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"actual destroyed item did not queue its photo");
        owner.checkLoginNotice(ref.ticket(),true);
        owner.checkLoginNotice(ref.ticket(),true);
        require(NativeChannelService.selected(srv,owner.getUUID(),obsolete)==null
                &&NativeChannelService.selected(srv,owner.getUUID(),oldChannels)==null,"old carrier retained authority");
        var command="maidweapon recoverphoto "+ref.ticket();
        command(stranger,command);
        require(store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"wrong player took claim");

        var inventory=owner.getInventory();
        for(int i=0;i<36;i++)inventory.setItem(i,new ItemStack(Items.COBBLESTONE,64));
        command(owner,command);
        require(store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"full inventory took claim");
        owner.checkLoginNotice(ref.ticket(),true);
        inventory.setItem(inventory.selected,ItemStack.EMPTY);
        command(owner,command);
        var photo=owner.getMainHandItem();
        require(NativeSoulSlabService.recoveryPhoto(photo)&&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.DELIVERED
                &&ref.equals(NativeChannelService.selected(srv,owner.getUUID(),photo)),"command did not deliver exactly one valid photo: "+photo+" / "+store.photoClaim(ref));
        owner.checkLoginNotice(ref.ticket(),false);
        command(owner,command);
        require(owner.getMainHandItem()==photo,"second command changed photo");
        var stalePhoto=photo.copy();

        var hit=new BlockHitResult(Vec3.atCenterOf(where.below()),Direction.UP,where.below(),false);
        var event=new PlayerInteractEvent.RightClickBlock(owner,InteractionHand.MAIN_HAND,where.below(),hit);
        NativeSoulSlabService.interact(event);
        require(event.isCanceled()&&event.getCancellationResult()==InteractionResult.SUCCESS
                &&owner.getMainHandItem().isEmpty()&&level.getEntity(id) instanceof EntityMaid,"photo did not release exact maid");
        var live=(EntityMaid)level.getEntity(id);
        require(live.getExperience()==23&&live.getMaidInv().getStackInSlot(0).getCount()==12,"photo lost stats or equipment");
        require(NativeChannelService.selected(srv,owner.getUUID(),stalePhoto)==null,"old photo was reauthorized");
        live.discard();owner.getInventory().clearContent();
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_BREAK_PHOTO_PASS: {}",profile);
    }
    /** Actual lethal native ItemEntity.hurt (and generic removal negatives), plus
     * a dormant White Fox and a published LIVE maid on one destroyed weapon. */
    public static void runExtended(ServerLevel level,BlockPos where) throws Exception {
        var owner=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"PhotoExtended"));
        var server=level.getServer();var store=NativeContractStore.get(server);
        level.getChunkAt(where);
        for(var source:java.util.List.of(level.damageSources().inFire(),level.damageSources().explosion(null,null))){
            var maid=new EntityMaid(level);maid.setOwnerUUID(owner.getUUID());maid.moveTo(where,0,0);
            var blade=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
            require(level.addFreshEntity(maid)&&PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"PhotoExtended",blade),"bind dropped blade");
            var ref=NativeChannelService.selected(server,owner.getUUID(),blade);
            require(ref!=null,"dropped exact reference");
            var drop=new net.minecraft.world.entity.item.ItemEntity(level,where.getX()+0.5,where.getY(),where.getZ()+0.5,blade);
            require(level.addFreshEntity(drop),"publish dropped blade");
            drop.hurt(source,1);
            require(!drop.isRemoved()&&store.photoClaim(ref)==null,"nonlethal fire or explosion");
            drop.hurt(source,100);
            require(drop.isRemoved()&&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"terminal dropped destruction");
            command(owner,"maidweapon recoverphoto "+ref.ticket());
            require(store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.DELIVERED,"offline holder dropped claim not delivered");
            owner.getInventory().clearContent();
        }
        // Native callbacks may replace the physical stack after a terminal shrink.
        // Retaining the same authority in the player's actual replacement inventory
        // is transfer, not loss. The original item event is insufficient evidence.
        var replacedMaid=new EntityMaid(level);replacedMaid.setOwnerUUID(owner.getUUID());replacedMaid.moveTo(where,0,0);
        var original=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
        require(level.addFreshEntity(replacedMaid)&&PortContractLifecycleTrial.capture(level,replacedMaid,owner.getUUID(),"PhotoExtended",original),"bind callback transfer");
        var replacedRef=NativeChannelService.selected(server,owner.getUUID(),original);
        var replacement=original.copy();
        owner.setItemInHand(InteractionHand.MAIN_HAND,original);original.setDamageValue(original.getMaxDamage()-1);
        original.hurtAndBreak(1,level,owner,item->owner.setItemInHand(InteractionHand.MAIN_HAND,replacement));
        require(original.isEmpty()&&store.photoClaim(replacedRef)==null&&replacedRef.equals(NativeChannelService.selected(server,owner.getUUID(),replacement)),
                "terminal callback retained replacement, no claim");
        replacement.setDamageValue(replacement.getMaxDamage()-1);
        var converted=replacement.hurtAndConvertOnBreak(1,Items.IRON_SWORD,owner,EquipmentSlot.MAINHAND);
        require(!converted.isEmpty()&&replacement.isEmpty()&&store.photoClaim(replacedRef)==null
                &&replacedRef.equals(NativeChannelService.selected(server,owner.getUUID(),converted)),"native conversion is not loss");
        owner.setItemInHand(InteractionHand.MAIN_HAND,converted);
        converted.setDamageValue(converted.getMaxDamage()-1);
        converted.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(converted.isEmpty()&&store.photoClaim(replacedRef).stage()==NativeContractStore.PhotoStage.AVAILABLE,
                "later true destruction of replacement still earns claim");
        owner.getInventory().clearContent();
        var maid=new EntityMaid(level);maid.setOwnerUUID(owner.getUUID());maid.moveTo(where,0,0);
        var blade=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
        require(level.addFreshEntity(maid)&&PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"PhotoExtended",blade),"bind generic discard");
        var ref=NativeChannelService.selected(server,owner.getUUID(),blade);
        var ordinaryDrop=new net.minecraft.world.entity.item.ItemEntity(level,where.getX()+0.5,where.getY(),where.getZ()+0.5,blade);
        require(level.addFreshEntity(ordinaryDrop),"publish generic drop");
        ordinaryDrop.discard();
        require(store.photoClaim(ref)==null&&ref.equals(NativeChannelService.selected(server,owner.getUUID(),blade)),"generic removal generated claim");
        require(NativeChannelService.convertExternal(server,owner.getUUID(),blade),"promote external");
        var white=com.maidweapon.port.fox.shrine.NativeShrineOffering.WHITE_ID;
        var grant=UUID.randomUUID();var binding=UUID.randomUUID();var op=UUID.randomUUID();
        var spiritId=NativeContractStore.intrinsicMaid(grant);
        var definition=new com.maidweapon.port.tlm.NativeIntrinsicSpirits.Definition(white,"Recovery White Fixture",(p,s)->false,
                m->{m.setExperience(17);m.getMaidInv().setStackInSlot(0,new ItemStack(Items.EMERALD,7));});
        var snapshot=com.maidweapon.port.tlm.NativeIntrinsicSpirits.snapshot(level,owner.getUUID(),spiritId,binding,definition,blade);
        var spirit=store.beginIntrinsic(owner.getUUID(),binding,grant,white,op,snapshot);
        com.maidweapon.port.storage.NativeTransferJournal.get(server).writeIntent(spirit,op,
                com.maidweapon.port.storage.NativeTransferJournal.Kind.CAPTURE,snapshot);
        store.completeCapture(spirit,op);
        blade.set(com.maidweapon.port.init.PortDataTypes.CONTRACT_CHANNELS.get(),new com.maidweapon.port.storage.ContractChannels(
                java.util.Optional.of(ref),java.util.List.of(new com.maidweapon.port.storage.ContractChannels.Intrinsic(white,spirit)),java.util.Optional.empty()));
        var live=PortContractLifecycleTrial.manifest(level,where,owner.getUUID(),blade);
        require(live!=null&&live.getUUID().equals(ref.maid()),"publish live external");
        var stale=blade.copy();
        owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
        blade.setDamageValue(blade.getMaxDamage()-1);
        blade.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(blade.isEmpty()&&!store.matchesLiveLease(ref)&&store.photoClaim(ref)==null
                &&level.getEntity(ref.maid())==live,"live maid must remain, no duplicate");
        require(store.photoClaim(spirit).stage()==NativeContractStore.PhotoStage.AVAILABLE
                &&NativeChannelService.selected(server,owner.getUUID(),stale)==null,"dormant special claim, stale carrier denied");
        command(owner,"maidweapon recoverphoto "+spirit.ticket());
        var photo=owner.getMainHandItem();
        require(NativeSoulSlabService.recoveryPhoto(photo)&&spirit.equals(NativeChannelService.selected(server,owner.getUUID(),photo)),"special photo delivery");
        var pos=where.offset(3,0,0);
        var event=new PlayerInteractEvent.RightClickBlock(owner,InteractionHand.MAIN_HAND,pos.below(),
                new BlockHitResult(Vec3.atCenterOf(pos.below()),Direction.UP,pos.below(),false));
        NativeSoulSlabService.interact(event);
        require(event.getCancellationResult()==InteractionResult.SUCCESS&&level.getEntity(spiritId) instanceof EntityMaid,
                "White Fox photo actual release");
        var released=(EntityMaid)level.getEntity(spiritId);
        require(released.getExperience()==17&&released.getMaidInv().getStackInSlot(0).getCount()==7
                &&store.originMatches(spiritId,java.util.Optional.of(white)),"special origin or data lost");
        var reboundBlade=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
        require(PortContractLifecycleTrial.capture(level,released,owner.getUUID(),"PhotoExtended",reboundBlade),"White Fox free-entity rebind");
        var rebound=NativeChannelService.selected(server,owner.getUUID(),reboundBlade);
        require(rebound!=null&&rebound.maid().equals(spiritId)&&!rebound.ticket().equals(spirit.ticket())
                &&store.originMatches(spiritId,java.util.Optional.of(white)),"special rebind lost grant or ticket");
        live.discard();owner.getInventory().clearContent();
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_EXTENDED_BREAK_PHOTO_PASS");
    }
    private static final class NoticePlayer extends net.neoforged.neoforge.common.util.FakePlayer {
        private final java.util.List<net.minecraft.network.chat.Component> messages=new java.util.ArrayList<>();
        NoticePlayer(ServerLevel level,GameProfile profile){super(level,profile);}
        @Override public void sendSystemMessage(net.minecraft.network.chat.Component text){
            if(messages!=null)messages.add(text);
        }
        private void checkLoginNotice(UUID ticket,boolean expected){
            messages.clear();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(this));
            long count=messages.stream().filter(m->containsCommand(m,"/maidweapon recoverphoto "+ticket)).count();
            require(count==(expected?1:0),"actual login reminder clickable command state "+count+" expected "+expected);
        }
        private static boolean containsCommand(net.minecraft.network.chat.Component component,String command){
            var click=component.getStyle().getClickEvent();
            if(click!=null&&click.getAction()==net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND&&command.equals(click.getValue()))return true;
            if(component.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable)
                for(Object arg:translatable.getArgs())if(arg instanceof net.minecraft.network.chat.Component child&&containsCommand(child,command))return true;
            return component.getSiblings().stream().anyMatch(c->containsCommand(c,command));
        }
    }

    /** Optional classes never link in an ordinary no-SlashBlade server. */
    private static final class SlashStandFixture {
        static ItemStack run(net.minecraft.server.MinecraftServer srv,net.minecraft.server.level.ServerPlayer owner,
                ItemStack sword,com.maidweapon.port.storage.ContractReference ref,
                net.minecraft.world.entity.decoration.ItemFrame stand){
            var store=NativeContractStore.get(srv);
            owner.setItemInHand(InteractionHand.MAIN_HAND,sword);
            require(stand.getItem().isEmpty(),"stand fixture occupied");
            stand.interact(owner,InteractionHand.MAIN_HAND);
            require(owner.getMainHandItem().isEmpty()&&ref.equals(NativeChannelService.displayReference(stand.getItem()))
                &&store.photoClaim(ref)==null,"blade stand transfer is not destruction");
            stand.interact(owner,InteractionHand.MAIN_HAND);
            sword=owner.getMainHandItem();
            require(stand.getItem().isEmpty()&&ref.equals(NativeChannelService.selected(srv,owner.getUUID(),sword)),
                "stand transfer back lost carrier authority");
            var state=mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(sword).orElseThrow();
            state.setDestructable(false);
            sword.setDamageValue(sword.getMaxDamage()-1);
            sword.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
            require(!sword.isEmpty()&&state.isBroken()&&store.photoClaim(ref)==null,
                "SlashBlade BreakEvent without destruction may not create a claim");
            state.setBroken(false);state.setDestructable(true);sword.setDamageValue(0);
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_SLASH_BREAK_EVENT_AND_STAND_NEGATIVE_PASS");
            return sword;
        }
    }
    private static final UUID RESTART_OWNER=UUID.fromString("3916ba8e-2233-4c63-a209-22f097a8a324");
    public static UUID prepareForRestart(ServerLevel level,BlockPos where){
        return prepareForRestart(level,where,new NoticePlayer(level,new GameProfile(RESTART_OWNER,"PhotoRestart")));
    }
    private static UUID prepareForRestart(ServerLevel level,BlockPos where,net.minecraft.server.level.ServerPlayer owner){
        var maid=new EntityMaid(level);
        maid.moveTo(where,0,0);
        maid.setOwnerUUID(owner.getUUID());
        var blade=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
        require(level.addFreshEntity(maid)&&PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"PhotoRestart",blade),
                "restart test capture");
        var ref=NativeChannelService.selected(level.getServer(),owner.getUUID(),blade);
        require(ref!=null,"restart exact ticket");
        owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
        blade.setDamageValue(blade.getMaxDamage()-1);
        blade.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(blade.isEmpty()&&NativeContractStore.get(level.getServer()).photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,
                "still unclaimed at clean stop");
        return ref.ticket();
    }
    public static void claimAfterRestart(ServerLevel level,UUID ticket){
        var owner=new NoticePlayer(level,new GameProfile(RESTART_OWNER,"PhotoRestart"));
        var server=level.getServer();
        owner.checkLoginNotice(ticket,true);
        command(owner,"maidweapon recoverphoto "+ticket);
        var photo=owner.getMainHandItem();
        var ref=NativeChannelService.selected(server,RESTART_OWNER,photo);
        require(NativeSoulSlabService.recoveryPhoto(photo)&&ref!=null&&ref.ticket().equals(ticket),
                "player can claim an outstanding photo after a real restart");
        owner.checkLoginNotice(ticket,false);
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_BREAK_PHOTO_RESTART_PASS");
    }
    private static final UUID PARTIAL_OWNER=UUID.fromString("5b65168c-6736-4e7a-8bb3-38725d94a22d");
    /** Persist the boundary after the actual player-file write but before receipt completion. */
    public static UUID preparePartialForRestart(ServerLevel level,BlockPos where) throws Exception{
        var owner=new NoticePlayer(level,new GameProfile(PARTIAL_OWNER,"PhotoPartial"));
        var ticket=prepareForRestart(level,where,owner);
        var server=level.getServer();var store=NativeContractStore.get(server);
        var ref=store.photoClaims(PARTIAL_OWNER).getFirst().ref();
        require(ref.ticket().equals(ticket),"partial fixture receipt");
        store.advancePhoto(ref,NativeContractStore.PhotoStage.AVAILABLE,NativeContractStore.PhotoStage.DELIVERING,5);
        store.confirmPhoto(server,store.photoClaim(ref));
        owner.getInventory().setItem(5,NativeSoulSlabService.recoveryPhoto(ref,store.readStored(ref)));
        owner.getInventory().setItem(6,new ItemStack(Items.STICK,17));
        com.maidweapon.port.fox.challenge.BlackFoxPlayerCheckpoint.confirm(owner);
        return ticket;
    }
    public static void claimPartialAfterRestart(ServerLevel level,UUID ticket) throws Exception{
        var owner=new NoticePlayer(level,new GameProfile(PARTIAL_OWNER,"PhotoPartial"));
        var server=level.getServer();var store=NativeContractStore.get(server);
        // FakePlayer is not attached to a connection: reproduce vanilla's actual
        // UUID-file load from the persisted player checkpoint, not a copied fixture item.
        var file=server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR)
                .resolve(PARTIAL_OWNER.toString()+".dat");
        owner.load(net.minecraft.nbt.NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(32L*1024*1024)));
        var ref=store.photoClaims(PARTIAL_OWNER).getFirst().ref();
        var present=owner.getInventory().getItem(5);
        require(ref.ticket().equals(ticket)&&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.DELIVERING
                &&NativeSoulSlabService.recoveryPhoto(present)&&NativeChannelService.selected(server,PARTIAL_OWNER,present)==null,
                "interrupted delivery must remain unusable until durable completion");
        owner.checkLoginNotice(ticket,true);
        command(owner,"maidweapon recoverphoto "+ticket);
        require(owner.getInventory().getItem(5)==present&&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.DELIVERED
                &&ref.equals(NativeChannelService.selected(server,PARTIAL_OWNER,present))
                &&owner.getInventory().getItem(6).getCount()==17,"partial completion must preserve exact existing photo and adjacent inventory");
        owner.checkLoginNotice(ticket,false);
        command(owner,"maidweapon recoverphoto "+ticket);
        int count=0;
        for(int i=0;i<owner.getInventory().getContainerSize();i++)if(NativeSoulSlabService.recoveryPhoto(owner.getInventory().getItem(i)))count++;
        require(count==1,"interrupted delivery duplicates photo");
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_BREAK_PHOTO_PARTIAL_RESTART_PASS");
    }
    private static void command(net.minecraft.server.level.ServerPlayer actor,String command) {
        try{actor.getServer().getCommands().getDispatcher().execute(command,actor.createCommandSourceStack());}
        catch(com.mojang.brigadier.exceptions.CommandSyntaxException failure){throw new IllegalStateException("Photo player command did not parse",failure);}
    }
    private static void require(boolean good,String description){
        if(!good)throw new IllegalStateException("Break photo regression: "+description);
    }
    private NativePhotoVerification(){}
}
