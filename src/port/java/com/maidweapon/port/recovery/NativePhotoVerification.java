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
        var owner=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"PhotoFixture"));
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
        var obsolete=sword.copy();
        var oldChannels=sword.copy();
        require(NativeChannelService.convertExternal(srv,owner.getUUID(),oldChannels),"test former ordinary channel");
        if(profile.equals("vanilla"))require(NativeChannelService.convertExternal(srv,owner.getUUID(),sword),"actually break a single-channel contract");
        var store=NativeContractStore.get(srv);

        owner.setItemInHand(InteractionHand.MAIN_HAND,sword);
        sword.setDamageValue(sword.getMaxDamage()-2);
        sword.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(!sword.isEmpty()&&store.photoClaim(ref)==null,"nonterminal wear");
        sword.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(sword.isEmpty()&&store.photoClaim(ref)!=null
                &&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"actual destroyed item did not queue its photo");
        require(NativeChannelService.selected(srv,owner.getUUID(),obsolete)==null
                &&NativeChannelService.selected(srv,owner.getUUID(),oldChannels)==null,"old carrier retained authority");
        var command="maidweapon recoverphoto "+ref.ticket();
        command(stranger,command);
        require(store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"wrong player took claim");

        var inventory=owner.getInventory();
        for(int i=0;i<36;i++)inventory.setItem(i,new ItemStack(Items.COBBLESTONE,64));
        command(owner,command);
        require(store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"full inventory took claim");
        inventory.setItem(inventory.selected,ItemStack.EMPTY);
        command(owner,command);
        var photo=owner.getMainHandItem();
        require(NativeSoulSlabService.recoveryPhoto(photo)&&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.DELIVERED
                &&ref.equals(NativeChannelService.selected(srv,owner.getUUID(),photo)),"command did not deliver exactly one valid photo: "+photo+" / "+store.photoClaim(ref));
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
    private static final UUID RESTART_OWNER=UUID.fromString("3916ba8e-2233-4c63-a209-22f097a8a324");
    public static UUID prepareForRestart(ServerLevel level,BlockPos where){
        var owner=FakePlayerFactory.get(level,new GameProfile(RESTART_OWNER,"PhotoRestart"));
        var maid=new EntityMaid(level);
        maid.moveTo(where,0,0);
        maid.setOwnerUUID(RESTART_OWNER);
        var blade=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
        require(level.addFreshEntity(maid)&&PortContractLifecycleTrial.capture(level,maid,RESTART_OWNER,"PhotoRestart",blade),
                "restart test capture");
        var ref=NativeChannelService.selected(level.getServer(),RESTART_OWNER,blade);
        require(ref!=null,"restart exact ticket");
        owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
        blade.setDamageValue(blade.getMaxDamage()-1);
        blade.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        require(blade.isEmpty()&&NativeContractStore.get(level.getServer()).photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,
                "still unclaimed at clean stop");
        return ref.ticket();
    }
    public static void claimAfterRestart(ServerLevel level,UUID ticket){
        var owner=FakePlayerFactory.get(level,new GameProfile(RESTART_OWNER,"PhotoRestart"));
        var server=level.getServer();
        command(owner,"maidweapon recoverphoto "+ticket);
        var photo=owner.getMainHandItem();
        var ref=NativeChannelService.selected(server,RESTART_OWNER,photo);
        require(NativeSoulSlabService.recoveryPhoto(photo)&&ref!=null&&ref.ticket().equals(ticket),
                "player can claim an outstanding photo after a real restart");
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_BREAK_PHOTO_RESTART_PASS");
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
