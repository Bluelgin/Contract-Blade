package com.maidweapon.port.fox.challenge;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.fox.FoxModelPackBootstrap;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.UUID;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.interact;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;

/** Only the opt-in disposable shrine command: real victory and original-player claim -> actual destruction -> photo. */
public final class NativeBlackRecoveryVerification {
    public static void run(ServerLevel level,BlockPos origin) throws Exception{
        require((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")),"opt-in shrine fixture");
        var owner=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BlackPhotoOwner"));
        var stranger=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BlackPhotoOther"));
        var anchor=origin.offset(NativeShrineRitualSites.BLACK_STAND);
        var whiteAt=origin.offset(NativeShrineRitualSites.WHITE_STAND);
        var type=BuiltInRegistries.ITEM.get(ResourceLocation.parse("slashblade:bladestand_2"));
        for(var pos:new BlockPos[]{anchor,whiteAt}){
            level.getChunkAt(pos);
            level.setBlockAndUpdate(pos.below(),Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(pos.east().below(),Blocks.STONE.defaultBlockState());
        }
        var white=BladeStandEntity.createInstanceFromPos(level,whiteAt,Direction.NORTH,type);
        white.addTag(NativeShrineOffering.STAND_TAG);white.setItem(NativeSlashBladeSupport.newWhite(level.registryAccess()));
        require(level.addFreshEntity(white),"new White offering stand");
        NativeShrineRitualSites.observe(white);
        var donor=NativeSlashBladeSupport.newWhite(level.registryAccess());
        BladeStateAccess.of(donor).orElseThrow().setKillCount(MaidWeaponConfig.SHRINE_WHITE_FOX_KILLS.get());
        owner.setItemInHand(InteractionHand.OFF_HAND,donor);owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CAKE));
        owner.moveTo(whiteAt.getX()+1,whiteAt.getY(),whiteAt.getZ(),0,0);
        interact(owner,white);interact(owner,white);
        require(NativeBlackFoxEscrow.whiteEligible(owner,owner.getMainHandItem()),"actual native White grant");
        var stand=BladeStandEntity.createInstanceFromPos(level,anchor,Direction.NORTH,type);
        var original=NativeSlashBladeSupport.newBlack(level.registryAccess());stand.setItem(original.copy());
        require(level.addFreshEntity(stand),"new Black stand");
        owner.moveTo(anchor.getX()+1,anchor.getY(),anchor.getZ(),0,0);
        stranger.moveTo(owner.getX(),owner.getY(),owner.getZ(),0,0);
        var server=level.getServer();var escrow=NativeBlackFoxEscrow.get(server);
        var point=new BlackFoxReturnPoint(level.dimension(),owner.getX(),owner.getY(),owner.getZ(),0,0,
                FoxChallengeArena.origin(FoxChallengeSavedData.get(server).durableCell(server,owner.getUUID())));
        var data=new CompoundTag();
        var fixture=server.getWorldPath(LevelResource.ROOT).resolve("black-photo-verification.dat");
        NativeBlackVictoryVerification.prepare(owner,stranger,stand,original,data,point,fixture);
        require(NativeBlackFoxEscrow.isHomeCarrier(stand.getItem()),"victory recognized exact original");
        owner.getInventory().clearContent();owner.getInventory().selected=0;
        require(escrow.pickup(owner,stand,true,true),"native original collection");
        var blade=owner.getMainHandItem();var ref=NativeChannelService.selected(server,owner.getUUID(),blade);
        require(ref!=null&&ref.maid().equals(NativeContractStore.intrinsicMaid(stand.getUUID())),"original Black Fox identity");
        BladeStateAccess.of(blade).orElseThrow().setDestructable(true);
        blade.setDamageValue(blade.getMaxDamage()-1);
        blade.hurtAndBreak(1,owner,EquipmentSlot.MAINHAND);
        var store=NativeContractStore.get(server);
        require(blade.isEmpty()&&store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"actual Black Fox durability destruction");
        var cmd="maidweapon recoverphoto "+ref.ticket();
        server.getCommands().getDispatcher().execute(cmd,stranger.createCommandSourceStack());
        require(store.photoClaim(ref).stage()==NativeContractStore.PhotoStage.AVAILABLE,"foreign claim denied");
        server.getCommands().getDispatcher().execute(cmd,owner.createCommandSourceStack());
        var photo=owner.getMainHandItem();
        require(NativeSoulSlabService.recoveryPhoto(photo)&&ref.equals(NativeChannelService.selected(server,owner.getUUID(),photo)),"Black Fox native photo");
        server.getCommands().getDispatcher().execute(cmd,owner.createCommandSourceStack());
        require(owner.getMainHandItem()==photo,"duplicate claim denied");
        var release=anchor.offset(4,2,0);level.getChunkAt(release);
        var event=new PlayerInteractEvent.RightClickBlock(owner,InteractionHand.MAIN_HAND,release.below(),
                new BlockHitResult(Vec3.atCenterOf(release.below()),Direction.UP,release.below(),false));
        NativeSoulSlabService.interact(event);
        require(event.getCancellationResult()==InteractionResult.SUCCESS&&level.getEntity(ref.maid()) instanceof EntityMaid,"Black Fox actual native release");
        var maid=(EntityMaid)level.getEntity(ref.maid());
        require(maid.getModelId().equals(FoxModelPackBootstrap.BLACK_MODEL)&&store.originMatches(ref.maid(),java.util.Optional.of(BlackFoxVictoryCapture.ID))
                &&!store.hasLiveLease(ref.maid())&&store.photoClaim(ref)==null&&escrow.hasVictory(owner.getUUID()),"same physical fox, same original grant and settled victory");
        var replacement=new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
        require(!com.maidweapon.port.tlm.PortContractLifecycleTrial.capture(level,maid,owner.getUUID(),"BlackPhotoOwner",replacement)
                &&level.getEntity(ref.maid())==maid,"Black Fox original-home rule preserved, no ordinary downgrade");
        maid.discard();owner.getInventory().clearContent();white.discard();stand.discard();
        LogUtils.getLogger().info("NATIVE_BLACK_FOX_BREAK_PHOTO_PASS");
    }
    private NativeBlackRecoveryVerification(){}
}
