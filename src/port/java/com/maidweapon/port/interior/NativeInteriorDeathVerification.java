package com.maidweapon.port.interior;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** Opt-in disposable dedicated-server fixture. Real event post, player save and native restore path. */
public final class NativeInteriorDeathVerification {
    static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("contractportverifyinteriordeath")
            .requires(source->source.hasPermission(4)).executes(ctx->run(ctx.getSource().getLevel())));
    }

    private static UUID actor;
    private static int mode;
    private static UUID xpActor;
    private static int xpReward;
    private static ServerLevel xpLevel;
    private static final List<net.minecraft.world.entity.ExperienceOrb> XP_ORBS=new ArrayList<>();
    public static void observeExperience(net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent event) {
        if (event.getEntity().getUUID().equals(xpActor) && !event.isCanceled()) xpReward=event.getDroppedExperience();
    }
    public static void observeOrb(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.getLevel()==xpLevel && event.getEntity() instanceof net.minecraft.world.entity.ExperienceOrb orb && !event.isCanceled())
            XP_ORBS.add(orb);
    }
    public static void mutateLast(LivingDropsEvent event) {
        if (!event.getEntity().getUUID().equals(actor)) return;
        if (mode == 1) event.setCanceled(true);
        if (mode == 2) {
            event.getDrops().clear();
            event.getDrops().add(drop((ServerPlayer)event.getEntity(), new ItemStack(Items.DIAMOND, 11)));
        }
    }
    @SuppressWarnings("unchecked")
    public static int run(ServerLevel world) {
        var server = world.getServer();
        var interior = server.getLevel(NativeInteriorService.DIMENSION);
        if (interior == null) throw new IllegalStateException("Interior missing");
        var owner = new NoticePlayer(interior, new GameProfile(UUID.randomUUID(), "InteriorDeathFixture"));
        owner.getInventory().clearContent();
        var keep = interior.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean prior = keep.get();
        Map<UUID, ServerPlayer> map = null;
        try {
            actor = owner.getUUID();
            keep.set(false, server);
            var special = new ItemStack(com.maidweapon.port.content.NativeContent.SWORD.get());
            special.set(DataComponents.CUSTOM_NAME, Component.literal("Interior death exact components"));
            var drops = new ArrayList<>(List.of(drop(owner, special), drop(owner, new ItemStack(Items.APPLE, 64))));
            check(!CommonHooks.onLivingDrops(owner, owner.damageSources().generic(), drops, false)
                    && drops.isEmpty(), "uncancelled final drops were not consumed");
            var first = ids(owner).getFirst();
            check(ids(owner).size() == 1, "first death receipt");
            mode = 1;
            drops.add(drop(owner, new ItemStack(Items.EMERALD)));
            check(CommonHooks.onLivingDrops(owner, owner.damageSources().generic(), drops, false)
                    && drops.size() == 1 && ids(owner).size() == 1, "canceled death modified");
            mode = 2;
            check(!CommonHooks.onLivingDrops(owner, owner.damageSources().generic(), drops, false)
                    && drops.isEmpty() && ids(owner).size() == 2, "modified final event");
            var second = ids(owner).getLast();
            mode = 0;
            keep.set(true, server);
            drops.add(drop(owner,new ItemStack(Items.GOLD_INGOT)));
            check(!CommonHooks.onLivingDrops(owner, owner.damageSources().generic(), drops,false)
                    && drops.size()==1 && ids(owner).size()==2,"keep inventory bypass");
            keep.set(false,server);

            // Read actual UUID file and reconstruct a new native player, independent of in-memory data.
            var path = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(actor + ".dat");
            var checkpoint = NbtIo.readCompressed(path,NbtAccounter.create(32L*1024*1024));
            var reloaded = new NoticePlayer(interior, owner.getGameProfile());
            reloaded.load(checkpoint);
            check(ids(reloaded).equals(List.of(first,second)),"native file reload");
            var clone = new NoticePlayer(world,owner.getGameProfile());
            clone.restoreFrom(reloaded,false);
            clone.setHealth(20);
            check(ids(clone).equals(List.of(first,second)),"native respawn clone");
            clone.notice.clear();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(clone,false));
            check(clone.notice.stream().anyMatch(m->m.getStyle().getClickEvent()!=null&&m.getStyle().getClickEvent().getValue().endsWith(first.toString())),"clickable respawn");
            clone.notice.clear();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(clone));
            check(clone.notice.stream().anyMatch(m->m.getStyle().getClickEvent()!=null&&m.getStyle().getClickEvent().getValue().endsWith(second.toString())),"clickable login");
            drops.clear();
            drops.add(drop(clone,new ItemStack(Items.COAL)));
            check(!CommonHooks.onLivingDrops(clone,clone.damageSources().generic(),drops,false)&&drops.size()==1,"outside untouched");

            // Register only this disposable test caller for the real production ownership check.
            var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
            field.setAccessible(true);
            map=(Map<UUID,ServerPlayer>)field.get(server.getPlayerList());
            check(map.putIfAbsent(actor,clone)==null,"duplicate fixture UUID");
            check(!NativeInteriorDeathRecovery.reclaim(clone,UUID.randomUUID()),"foreign receipt accepted");
            for(int i=0;i<36;i++)clone.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
            check(!NativeInteriorDeathRecovery.reclaim(clone,first)&&ids(clone).size()==2,"full inventory changed receipt");
            clone.getInventory().setItem(0,new ItemStack(Items.APPLE,60));
            check(NativeInteriorDeathRecovery.reclaim(clone,first)&&clone.getInventory().getItem(0).getCount()==64
                    &&ids(clone).size()==2,"partial claim failed");
            clone.getInventory().setItem(1,ItemStack.EMPTY);
            clone.getInventory().setItem(2,ItemStack.EMPTY);
            check(NativeInteriorDeathRecovery.reclaim(clone,first)
                    && ItemStack.isSameItemSameComponents(special,clone.getInventory().getItem(1))
                    && clone.getInventory().getItem(2).is(Items.APPLE)&&clone.getInventory().getItem(2).getCount()==60
                    && !NativeInteriorDeathRecovery.reclaim(clone,first),"exact special stack/duplicate claim");
            clone.getInventory().setItem(3,ItemStack.EMPTY);
            check(NativeInteriorDeathRecovery.reclaim(clone,second)
                    &&clone.getInventory().getItem(3).is(Items.DIAMOND)&&clone.getInventory().getItem(3).getCount()==11
                    &&ids(clone).isEmpty(),"only modified actual event items");
            var confirmed=NbtIo.readCompressed(path,NbtAccounter.create(32L*1024*1024));
            var settled=new NoticePlayer(world,owner.getGameProfile());settled.load(confirmed);
            check(ids(settled).isEmpty()&&settled.getInventory().getItem(3).getCount()==11,"settled native restart");
            // Exercise vanilla's real inventory-drop and XP-orb path as well.
            var actual = new NoticePlayer(interior,new GameProfile(UUID.randomUUID(),"InteriorNativeDeath"));
            actual.moveTo(0.5,100,0.5,0,0);
            interior.getChunkAt(actual.blockPosition());
            actual.getInventory().setItem(0,new ItemStack(Items.BREAD,13));
            actual.experienceLevel=5;
            xpActor=actual.getUUID();xpLevel=interior;xpReward=-1;XP_ORBS.clear();
            actual.nativeDrop();
            check(actual.getInventory().getItem(0).isEmpty()&&ids(actual).size()==1,"native inventory drop path");
            check(xpReward==35&&XP_ORBS.stream().allMatch(orb->orb.isAddedToLevel()&&!orb.isRemoved())
                    &&XP_ORBS.stream().mapToInt(net.minecraft.world.entity.ExperienceOrb::getValue).sum()==35,
                    "native XP reward and accepted orb publication");
            XP_ORBS.forEach(net.minecraft.world.entity.ExperienceOrb::discard);
            var respawned=new NoticePlayer(world,actual.getGameProfile());
            respawned.restoreFrom(actual,false);
            check(respawned.experienceLevel==0&&ids(respawned).size()==1,"native XP loss or receipt clone");
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_INTERIOR_DEATH_PASS: final event, cancel/modify, keepInventory, outside, two receipts, native file reload/clone, hints, full/partial, special stack, duplicate, settled restart, vanilla inventory drops and XP loss");
            return 1;
        } catch (Exception error) {
            throw new IllegalStateException("Native interior death verification",error);
        } finally {
            if (map!=null) map.remove(actor);
            keep.set(prior,server);
            actor=null;mode=0;xpActor=null;xpLevel=null;XP_ORBS.clear();
        }
    }
    private static ItemEntity drop(ServerPlayer p,ItemStack stack){return new ItemEntity(p.level(),p.getX(),p.getY(),p.getZ(),stack);}
    private static List<UUID> ids(ServerPlayer p){
        var result=new ArrayList<UUID>();
        for(var item : p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(NativeInteriorDeathRecovery.KEY)
                .getList("receipts",Tag.TAG_COMPOUND)) result.add(((CompoundTag)item).getUUID("id"));
        return result;
    }
    private static void check(boolean ok,String detail){if(!ok)throw new IllegalStateException(detail);}
    private static final class NoticePlayer extends FakePlayer {
        final List<Component> notice = new ArrayList<>();
        NoticePlayer(ServerLevel level,GameProfile profile){super(level,profile);}
        void nativeDrop(){dropAllDeathLoot(serverLevel(),damageSources().generic());}
        @Override public void sendSystemMessage(Component message){if(notice!=null)notice.add(message);}
    }
    private NativeInteriorDeathVerification(){}
}
