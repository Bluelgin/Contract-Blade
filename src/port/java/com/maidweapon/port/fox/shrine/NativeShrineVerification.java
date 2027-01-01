package com.maidweapon.port.fox.shrine;

import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.fox.FoxModelPackBootstrap;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Opt-in disposable server verification of real template, native stand and native TLM lifecycle. */
public final class NativeShrineVerification {
    public static int run(ServerLevel level){
        try{
            check((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify"))&&NativeSlashBladeSupport.loaded(),"optional runtime required");
            var template=level.getStructureManager().get(ResourceLocation.parse("maid_weapon:shinkitsu_shrine")).orElseThrow();
            check(template.getSize().equals(new net.minecraft.core.Vec3i(47,15,47)),"authored dimensions");
            var spawn=new ChunkPos(level.getSharedSpawnPos());
            var origin=new BlockPos(spawn.getMinBlockX()+32,level.getMinBuildHeight()+24,spawn.getMinBlockZ()+32);
            // Same per-chunk clipping as world generation, not nine copies of the full stand.
            for(int dx=0;dx<48;dx+=16)for(int dz=0;dz<48;dz+=16){
                var cell=origin.offset(dx,0,dz);level.getChunkAt(cell);
                var bounds=new BoundingBox(cell.getX(),level.getMinBuildHeight(),cell.getZ(),
                    cell.getX()+15,level.getMaxBuildHeight()-1,cell.getZ()+15);
                check(template.placeInWorld(level,origin,origin,NativeShrinePiece.settings().setBoundingBox(bounds),level.getRandom(),2),
                    "template placement failed");
            }
            var stands=level.getEntitiesOfClass(ItemFrame.class,new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(origin),net.minecraft.world.phys.Vec3.atLowerCornerOf(origin.offset(47,15,47))).inflate(2),
                NativeShrineOffering::isProtected);
            check(stands.size()==1,"expected one native offering stand, found "+stands.size());
            var stand=stands.getFirst();
            check(NativeSlashBladeSupport.isWhite(stand.getItem()),"native named blade missing");
            var original=stand.getItem().copy();
            var p=FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"ShrineOwner"));
            var stranger=FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"ShrineOther"));
            p.getInventory().clearContent();stranger.getInventory().clearContent();
            p.getInventory().selected=0;stranger.getInventory().selected=0;
            p.moveTo(stand.getX()+1,stand.getY(),stand.getZ(),0,0);
            stranger.moveTo(stand.getX()+1,stand.getY(),stand.getZ(),0,0);
            var donor=NativeSlashBladeSupport.newWhite(level.registryAccess());
            check(!NativeShrineOffering.isHomeCarrier(donor),"ordinary named blade is a shrine home");
            int threshold=MaidWeaponConfig.SHRINE_WHITE_FOX_KILLS.get();
            check(threshold>0,"disposable fixture requires positive threshold");
            NativeSlashBladeSupport.fixtureKills(donor,threshold-1);
            p.setItemInHand(InteractionHand.OFF_HAND,donor);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CAKE));
            click(p,stand,InteractionHand.MAIN_HAND);
            check(p.getMainHandItem().is(Items.CAKE)&&!p.getMainHandItem().isEmpty(),"under threshold consumed cake");
            NativeSlashBladeSupport.fixtureKills(donor,threshold);
            click(p,stand,InteractionHand.MAIN_HAND);
            check(p.getMainHandItem().isEmpty()&&NativeShrineOffering.isProtected(stand),"offer consumed incorrectly or gave blade immediately");
            click(stranger,stand,InteractionHand.MAIN_HAND);
            check(stranger.getMainHandItem().isEmpty()&&NativeShrineOffering.isProtected(stand),"foreign claim");
            stand.hurt(p.damageSources().playerAttack(p),1);
            check(NativeShrineOffering.isProtected(stand)&&ItemStack.isSameItemSameComponents(original,stand.getItem()),"stand attack changed offering");
            click(p,stand,InteractionHand.MAIN_HAND);
            var blade=p.getMainHandItem();
            check(NativeShrineOffering.originalHome(p,blade)&&stand.getItem().isEmpty(),"formal claim missing");
            check(NativeChannelService.selected(level.getServer(),p.getUUID(),blade)!=null,"missing stored native authority");
            check(NativeChannelService.selected(level.getServer(),stranger.getUUID(),blade)==null,"foreign authority");
            check(ContractAbilityProgressionService.query(p,blade,WhiteFoxBlessingGrowth.ID).status()
                ==ContractAbilityProgressionService.Status.DENIED,"an original home alone must not award the Black Fox victory blessing");
            // Move to an unobstructed position; the shrine stand itself is inside authored geometry.
            p.moveTo(origin.getX()+8.5,origin.getY()+19,origin.getZ()+8.5,0,0);
            level.getChunkAt(p.blockPosition());
            check(NativeCompanionService.manifestRequested(p,blade),"white fox manifest refused");
            var live=NativeChannelService.selectedLive(level.getServer(),p.getUUID(),blade);
            check(live!=null&&live.getModelId().equals(FoxModelPackBootstrap.WHITE_MODEL),"white fox native model/identity missing");
            live.getMaidInv().setStackInSlot(0,new ItemStack(Items.DIAMOND,3));
            check(NativeCompanionService.recallRequested(p,blade,live),"white fox recall refused");
            check(NativeChannelService.selected(level.getServer(),p.getUUID(),blade)!=null,"white recall lost authority");
            check(NativeCompanionService.manifestRequested(p,blade),"white fox remanifest refused");
            live=NativeChannelService.selectedLive(level.getServer(),p.getUUID(),blade);
            check(live!=null&&live.getMaidInv().getStackInSlot(0).getCount()==3,"white inventory lost");
            check(NativeCompanionService.recallRequested(p,blade,live),"white final recall refused");
            NativePurifyingEdgeVerification.run(p,stranger,blade,donor);
            NativeWhiteFoxTransferVerification.run(p,stranger,blade);
            var offhandBefore=p.getOffhandItem();
            NativeContractIntakeVerification.run(p,stranger,donor,original,threshold);
            p.setItemInHand(InteractionHand.OFF_HAND,offhandBefore);
            var destructible=new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse("slashblade:slashblade")));
            mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(destructible).orElseThrow().setDestructable(true);
            com.maidweapon.port.recovery.NativePhotoVerification.run(level,level.getSharedSpawnPos().offset(4,75,0),destructible,"slashblade",stand);
            com.maidweapon.port.fox.challenge.NativeBlackArenaVerification.run(level.getServer());
            com.maidweapon.port.fox.challenge.NativeBlackComboVerification.run(level.getServer());
            com.maidweapon.port.fox.challenge.NativeBlackBossVerification.run(level.getServer());
            // This independent successful victory creates its own persistent Black
            // Fox identity, even after the recovered maid is released. Abrupt
            // escrow fixtures must start with no such identities: victory-replace
            // asserts zero, later victory stages assert exactly one globally.
            // The normal shrine smoke still requires NATIVE_BLACK_FOX_BREAK_PHOTO_PASS.
            if (com.maidweapon.port.NativeBuildProfile.property("contractblade.escrowCrash") == null)
                com.maidweapon.port.fox.challenge.NativeBlackRecoveryVerification.run(level,origin.offset(64,120,0));
            com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.prepare(
                p,stranger,origin,(mods.flammpfeil.slashblade.entity.BladeStandEntity)stand);
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_SHRINE_PASS: nine clipped chunks, one real native stand, kill threshold, cake, foreign claim, stand attack, original home, white route, native TLM manifest/recall");
            return 1;
        }catch(Throwable failure){
            com.mojang.logging.LogUtils.getLogger().error("NATIVE_SHRINE_FAIL",failure);return 0;
        }
    }
    /** Default-release verification: a real legacy named offering stays protected and unclaimed. */
    public static void verifyClosed(ServerLevel level) {
        check(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled(),"closed-profile fixture must not opt in");
        check(NativeSlashBladeSupport.loaded(),"authentic SlashBlade required");
        var p=FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"ClosedShrineOwner"));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        check(p.isAlive()&&!p.isSpectator()&&!p.isCreative()&&p.containerMenu==p.inventoryMenu,"survival interaction fixture");
        p.getInventory().selected=0;
        var stand=(ItemFrame)net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
            .get(ResourceLocation.parse("slashblade:blade_stand_entity")).create(level);
        check(stand!=null,"native stand missing");
        try {
            stand.addTag(NativeShrineOffering.STAND_TAG); stand.setPos(p.getX()+1,p.getY(),p.getZ());
            check(p.distanceToSqr(stand)<=64,"closed fixture not near stand");
            var original=NativeSlashBladeSupport.newWhite(level.registryAccess());
            check(!original.isEmpty(),"native named blade missing");
            stand.setItem(original.copy());
            var donor=NativeSlashBladeSupport.newWhite(level.registryAccess());
            NativeSlashBladeSupport.fixtureKills(donor,MaidWeaponConfig.SHRINE_WHITE_FOX_KILLS.get());
            var donorBefore=donor.copy();
            p.setItemInHand(InteractionHand.OFF_HAND,donor);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CAKE));
            click(p,stand,InteractionHand.MAIN_HAND);
            check(p.getMainHandItem().is(Items.CAKE)&&p.getMainHandItem().getCount()==1&&ItemStack.isSameItemSameComponents(donorBefore,p.getOffhandItem()),"closed offering consumed cake or donor");
            stand.getPersistentData().putUUID("MaidWeaponShrineOfferingPlayer",p.getUUID());
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            check(!NativeShrineOffering.canClaim(p,stand),"closed profile allowed eligible legacy offering");
            check(com.maidweapon.port.tlm.NativeIntrinsicSpirits.claimShrineWhite(p,stand).isEmpty(),"closed profile minted white contract");
            click(p,stand,InteractionHand.MAIN_HAND);
            check(p.getMainHandItem().isEmpty() && ItemStack.isSameItemSameComponents(original,stand.getItem())
                && ItemStack.isSameItemSameComponents(donorBefore,p.getOffhandItem()) && stand.getPersistentData().getUUID("MaidWeaponShrineOfferingPlayer").equals(p.getUUID()),
                "closed offering altered blade or payment");
            com.maidweapon.port.network.NativeFoxScopeVerification.verifyClosed(p);
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_FOX_SCOPE_CLOSED_PASS");
        }finally { p.getInventory().clearContent(); stand.discard(); }
    }
    private static void click(ServerPlayer player,ItemFrame stand,InteractionHand hand){
        var event=new PlayerInteractEvent.EntityInteract(player,hand,stand);
        NeoForge.EVENT_BUS.post(event);check(event.isCanceled(),"protected interaction not owned");
    }
    private static void check(boolean result,String reason){if(!result)throw new IllegalStateException(reason);}
    private NativeShrineVerification(){}
}
