package com.maidweapon.port.tlm;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.storage.NativeChannelService;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.UUID;

/** Actual disposable-world release -> save -> reboot -> same maid recapture. */
final class NativeSlabRestartVerification {
    private static final UUID OWNER=UUID.fromString("e72537a8-b334-44bd-8e52-e3403addc73e");
    static UUID prepare(ServerLevel level, BlockPos pos) {
        level.getChunkAt(pos);
        var owner=FakePlayerFactory.get(level,new GameProfile(OWNER,"SlabRestart"));
        var original=new EntityMaid(level);
        original.setOwnerUUID(OWNER);
        original.setExperience(31);
        original.moveTo(pos,0,0);
        var id=original.getUUID();
        require(level.addFreshEntity(original),"spawn");
        var blade=new ItemStack(NativeContent.SWORD.get());
        require(PortContractLifecycleTrial.capture(level,original,OWNER,"SlabRestart",blade),"bind");
        var empty=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
        var filled=NativeSoulSlabService.extract(owner,blade,empty);
        require(NativeSoulSlabService.filled(filled),"extract");
        owner.setItemInHand(InteractionHand.MAIN_HAND,filled);
        var event=new PlayerInteractEvent.RightClickBlock(owner,InteractionHand.MAIN_HAND,pos.below(),
                new BlockHitResult(Vec3.atCenterOf(pos.below()),Direction.UP,pos.below(),false));
        NativeSoulSlabService.interact(event);
        require(event.getCancellationResult()==InteractionResult.SUCCESS,"release");
        require(level.getEntity(id) instanceof EntityMaid,"released entity");
        var maid=(EntityMaid)level.getEntity(id);
        maid.setNoAi(true);
        maid.setNoGravity(true);
        return id;
    }
    static void verify(ServerLevel level, UUID id) {
        var owner=FakePlayerFactory.get(level,new GameProfile(OWNER,"SlabRestart"));
        require(level.getEntity(id) instanceof EntityMaid,"live entity survived restart");
        var maid=(EntityMaid)level.getEntity(id);
        require(maid.getExperience()==31,"original data");
        var empty=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
        owner.setItemInHand(InteractionHand.MAIN_HAND,empty);
        var event=new InteractMaidEvent(owner,maid,empty);
        NeoForge.EVENT_BUS.post(event);
        var filled=owner.getMainHandItem();
        var authority=NativeChannelService.selected(level.getServer(),OWNER,filled);
        require(event.isCanceled()&&maid.isRemoved()&&authority!=null&&authority.maid().equals(id),"recapture of exact released entity after restart");
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_SLAB_RECAPTURE_RESTART_PASS");
    }
    private static void require(boolean value,String check) {
        if(!value)throw new IllegalStateException("Soul slab restart: "+check);
    }
    private NativeSlabRestartVerification(){}
}
