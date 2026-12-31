package com.maidweapon.port.fox.shrine;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.info.models.ServerMaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.fox.FoxModelPackBootstrap;
import com.maidweapon.port.menu.NativeMaidInjectorMenu;
import com.maidweapon.port.network.NativeContractTooltipNetwork;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.NativeSoulSlabService;
import com.mojang.logging.LogUtils;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Disposable optional-SlashBlade fixture, reached only from the existing native shrine verifier. */
final class NativeContractIntakeVerification {
    static void run(ServerPlayer owner,ServerPlayer stranger,ItemStack ordinary,ItemStack white,int threshold)
            throws ReflectiveOperationException {
        var level=owner.serverLevel();
        var before=owner.getMainHandItem();
        try {
            com.maidweapon.port.mastery.NativeSlashMasteryVerification.run(level,ordinary);
            direct(owner,stranger,ordinary);
            table(owner,stranger,ordinary);
            noWhiteArt(owner,stranger,white,threshold);
        } finally {
            owner.setItemInHand(InteractionHand.MAIN_HAND,before);
        }
        LogUtils.getLogger().info("NATIVE_CONTRACT_INTAKE_PASS: dedicated direct, armed refusal, SlashBlade table-to-recall-to-extract, missing-art White Fox claim exactly once");
    }

    private static void direct(ServerPlayer owner,ServerPlayer other,ItemStack slash) {
        var level=owner.serverLevel();
        var foreign=maid(owner,other);
        var fresh=new ItemStack(NativeContent.SWORD.get());
        try {
            owner.setItemInHand(InteractionHand.MAIN_HAND,slash.copy());
            var vanilla=new PlayerInteractEvent.EntityInteract(owner,InteractionHand.MAIN_HAND,foreign);
            NeoForge.EVENT_BUS.post(vanilla);
            require(!vanilla.isCanceled()&&!foreign.isRemoved(),"ordinary slashblade cannot direct capture");
            owner.setItemInHand(InteractionHand.MAIN_HAND,fresh);
            var denied=new PlayerInteractEvent.EntityInteract(owner,InteractionHand.MAIN_HAND,foreign);
            NeoForge.EVENT_BUS.post(denied);
            require(denied.isCanceled()&&denied.getCancellationResult()==InteractionResult.FAIL&&!foreign.isRemoved()
                    &&NativeChannelService.displayReference(fresh)==null,"failed dedicated capture consumes the native interaction without consuming maid");
        } finally { foreign.discard(); }
        for(var item:java.util.List.of(NativeContent.SWORD.get(),NativeContent.FAST.get(),NativeContent.HEAVY.get())){
            var blade=new ItemStack(item);
            var own=maid(owner,owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND,blade);
            var click=new PlayerInteractEvent.EntityInteract(owner,InteractionHand.MAIN_HAND,own);
            NeoForge.EVENT_BUS.post(click);
            require(click.isCanceled()&&click.getCancellationResult().consumesAction()&&own.isRemoved()
                    &&NativeChannelService.selected(level.getServer(),owner.getUUID(),blade)!=null,
                    "empty dedicated variants capture without altar");
            var already=new PlayerInteractEvent.EntityInteract(owner,InteractionHand.MAIN_HAND,owner);
            NeoForge.EVENT_BUS.post(already);
            require(!already.isCanceled(),"bound blade does not intercept a normal entity interaction");
        }
    }

    private static void table(ServerPlayer owner,ServerPlayer stranger,ItemStack original) {
        var world=owner.serverLevel();
        var tableAt=owner.blockPosition().offset(1,0,0);
        world.setBlockAndUpdate(tableAt,NativeContent.INJECTOR.get().defaultBlockState());
        var menu=new NativeMaidInjectorMenu(71,owner.getInventory(),tableAt);
        var slash=original.copy();
        var nativeMaid=maid(owner,owner);var uuid=nativeMaid.getUUID();
        nativeMaid.setCustomName(net.minecraft.network.chat.Component.literal("契约测试狐"));
        nativeMaid.setFavorability(170);
        nativeMaid.getMaidInv().setStackInSlot(0,new ItemStack(Items.DIAMOND,4));
        var slab=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
        owner.setItemInHand(InteractionHand.MAIN_HAND,slab);
        NeoForge.EVENT_BUS.post(new InteractMaidEvent(owner,nativeMaid,slab));
        var filled=owner.getMainHandItem();
        require(NativeSoulSlabService.filled(filled)&&nativeMaid.isRemoved(),"native TLM soul slab produced");
        owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        require(menu.getSlot(0).mayPlace(slash)
                &&menu.getSlot(0).mayPlace(new ItemStack(Items.IRON_SWORD))
                &&menu.getSlot(0).mayPlace(new ItemStack(Items.BOW))
                &&!menu.getSlot(0).mayPlace(new ItemStack(Items.COBBLESTONE)),"legacy compatible weapon slot");
        menu.getSlot(0).setByPlayer(slash);menu.getSlot(1).setByPlayer(filled);
        require(menu.canInject()&&!menu.clickMenuButton(stranger,0)&&filled.getCount()==1,"cannot use another player's open altar");
        require(menu.clickMenuButton(owner,0),"real ordinary slashblade imports soul slab");
        var bound=menu.getSlot(2).getItem();
        var empty=menu.getSlot(3).getItem();
        require(bound.is(original.getItem())&&NativeSlashBladeSupport.kills(bound)==NativeSlashBladeSupport.kills(original),
                "own blade identity and counters remain");
        var stale=bound.copy();
        var ticket=NativeChannelService.displayReference(bound).ticket();
        var sealedView=NativeContractTooltipNetwork.describe(owner,bound,ticket);
        require(sealedView!=null&&!sealedView.away()&&sealedView.name().equals("契约测试狐")
                &&sealedView.favorability()==170&&sealedView.level()>0&&sealedView.max()>0
                &&NativeContractTooltipNetwork.describe(stranger,bound,ticket)==null,
                "tooltip uses sealed server name, favorability, mastery and resonance without holding the blade");
        owner.setItemInHand(InteractionHand.MAIN_HAND,bound);
        require(NativeCompanionService.manifestRequested(owner,bound),"bound slashblade manifests through ordinary carrier");
        var live=NativeChannelService.selectedLive(world.getServer(),owner.getUUID(),bound);
        require(live!=null&&live.getUUID().equals(uuid)&&live.getMaidInv().getStackInSlot(0).getCount()==4,
                "same maid and inventory after manifestation");
        live.setCustomName(net.minecraft.network.chat.Component.literal("显现测试狐"));
        var liveView=NativeContractTooltipNetwork.describe(owner,bound,ticket);
        require(liveView!=null&&liveView.away()&&liveView.name().equals("显现测试狐"),"tooltip reads live name and state");
        require(NativeCompanionService.recallRequested(owner,bound,live),"bound slashblade can recall");
        var newView=NativeContractTooltipNetwork.describe(owner,bound,NativeChannelService.displayReference(bound).ticket());
        require(newView!=null&&!newView.away()&&newView.name().equals("显现测试狐")
                &&NativeContractTooltipNetwork.describe(owner,stale,ticket)==null,"tooltip rejects stale ticket after recall");
        menu.getSlot(2).set(ItemStack.EMPTY);menu.getSlot(3).set(ItemStack.EMPTY);
        menu.getSlot(0).setByPlayer(bound);menu.getSlot(1).setByPlayer(empty);
        require(menu.isExtracting()&&menu.clickMenuButton(owner,0)
                &&NativeSoulSlabService.filled(menu.getSlot(3).getItem())
                &&NativeSoulSlabService.blankWeapon(menu.getSlot(2).getItem())
                &&NativeChannelService.selected(world.getServer(),owner.getUUID(),stale)==null,
                "extraction preserves blade, invalidates copied ticket");
    }

    private static void noWhiteArt(ServerPlayer owner,ServerPlayer stranger,ItemStack original,int threshold)
            throws ReflectiveOperationException {
        var level=owner.serverLevel();var home=owner.blockPosition().offset(2,0,0);
        level.setBlockAndUpdate(home.below(),Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        var type=BuiltInRegistries.ITEM.get(ResourceLocation.parse("slashblade:bladestand_2"));
        var stand=BladeStandEntity.createInstanceFromPos(level,home,Direction.NORTH,type);
        stand.addTag(NativeShrineOffering.STAND_TAG);
        stand.setItem(original.copy());require(level.addFreshEntity(stand),"second native stand");
        var models=ServerMaidModels.getInstance();
        var field=models.getClass().getDeclaredField("idInfoMap");field.setAccessible(true);
        @SuppressWarnings("unchecked") var info=(java.util.Map<String,Object>)field.get(models);
        var model=info.remove(FoxModelPackBootstrap.WHITE_MODEL);
        require(model!=null,"baseline server supplied native White Fox model");
        var donor=original.copy();NativeSlashBladeSupport.fixtureKills(donor,threshold);
        owner.setItemInHand(InteractionHand.OFF_HAND,donor);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CAKE));
        try {
            interact(owner,stand);
            require(owner.getMainHandItem().isEmpty()&&NativeShrineOffering.isProtected(stand),"cake accepts while missing art");
            interact(stranger,stand);
            require(NativeShrineOffering.isProtected(stand),"stranger cannot take reserved white fox");
            interact(owner,stand);
            var blade=owner.getMainHandItem();
            require(NativeShrineOffering.originalHome(owner,blade)&&stand.getItem().isEmpty(),"cosmetic failure cannot block paid grant");
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);interact(owner,stand);
            require(owner.getMainHandItem().isEmpty(),"no second original");
        } finally {
            info.put(FoxModelPackBootstrap.WHITE_MODEL,model);
            stand.discard();
        }
    }

    private static EntityMaid maid(ServerPlayer near,ServerPlayer owner) {
        var level=near.serverLevel();var entity=new EntityMaid(level);
        entity.setOwnerUUID(owner.getUUID());
        entity.setPos(near.getX()+1,near.getY(),near.getZ());
        require(level.addFreshEntity(entity),"publish fixture maid");
        return entity;
    }

    private static void interact(ServerPlayer player,BladeStandEntity stand) {
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player,InteractionHand.MAIN_HAND,stand));
    }

    private static void require(boolean ok,String condition) {
        if(!ok)throw new IllegalStateException("Contract intake verification: "+condition);
    }
    private NativeContractIntakeVerification(){}
}
