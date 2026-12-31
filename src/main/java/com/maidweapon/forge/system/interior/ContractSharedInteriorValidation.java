package com.maidweapon.forge.system.interior;

import com.maidweapon.forge.api.IntrinsicSpiritApi;
import com.maidweapon.forge.compat.tlm.TlmEntityAdapter;
import com.maidweapon.forge.init.ModItems;
import com.maidweapon.forge.system.MaidEntityDataCodec;
import com.maidweapon.forge.system.contract.ContractCarrierData;
import com.maidweapon.forge.system.contract.ContractLifecycleService;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;

import java.util.*;

/** Development-only headless native storage/real key use fixture. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = "maid_weapon")
public final class ContractSharedInteriorValidation {
    /** No network client in this fixture. Only the player teleport boundary is simulated. */
    private static final class Visitor extends FakePlayer {
        Visitor(ServerLevel level, UUID id) { super(level, new GameProfile(id, "SharedFixture")); }
        @Override public void teleportTo(ServerLevel level, double x, double y, double z, float yaw, float pitch) {
            setServerLevel(level);
            moveTo(x, y, z, yaw, pitch);
        }
        // Real vanilla Player.dropEquipment / Inventory.dropAll / captured ItemEntities /
        // ForgeHooks.onLivingDrops, but without the client-only ServerPlayer.die packet.
        void nativeDeath() {
            setHealth(0);
            var source = level().damageSources().generic();
            require(!ForgeHooks.onLivingDeath(this, source), "native death admission");
            dropAllDeathLoot(source);
        }
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException("Shared interior fixture: " + reason);
    }

    private static ItemStack contract(Visitor p) throws ReflectiveOperationException {
        ItemStack carrier = new ItemStack(ModItems.MAID_SWORD.get());
        Entity maid = (Entity) TlmEntityAdapter.maidClass().getConstructor(Level.class).newInstance(p.level());
        maid.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0);
        TlmEntityAdapter.tame(maid, p);
        require(p.serverLevel().addFreshEntity(maid), "native maid spawn");
        require(ContractLifecycleService.capture(p, maid, carrier, false), "native capture");
        require(maid.isRemoved(), "one stored authority");
        return carrier;
    }

    private static boolean key(Visitor p) {
        return p.getMainHandItem().getItem().use(p.level(), p, InteractionHand.MAIN_HAND).getResult().consumesAction();
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void command(net.minecraftforge.event.RegisterCommandsEvent event) {
        if (!Boolean.getBoolean("contractblade.home.nativeValidation")) return;
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("validate-shared-interior")
                .requires(source -> source.hasPermission(2)).executes(ctx -> {
                    try {
                        run(ctx.getSource().getServer().overworld());
                        ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("SHARED_INTERIOR_NATIVE_PASS"), false);
                        return 1;
                    } catch (Exception failure) {
                        failure.printStackTrace();
                        ctx.getSource().sendFailure(net.minecraft.network.chat.Component.literal("SHARED_INTERIOR_NATIVE_FAIL " + failure));
                        return 0;
                    }
                }));
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("validate-shared-restart-prepare")
                .requires(source -> source.hasPermission(2)).executes(ctx -> {
                    try {
                        restartPrepare(ctx.getSource().getServer().overworld());
                        ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("SHARED_RESTART_PREPARED"), false);
                        return 1;
                    } catch (Exception failure) {
                        failure.printStackTrace();
                        ctx.getSource().sendFailure(net.minecraft.network.chat.Component.literal("SHARED_RESTART_PREPARE_FAIL " + failure));
                        return 0;
                    }
                }));
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("validate-shared-restart-verify")
                .requires(source -> source.hasPermission(2)).executes(ctx -> {
                    try {
                        boolean done = restartVerify(ctx.getSource().getServer().overworld(), false);
                        ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal(
                                done ? "SHARED_RESTART_VERIFY_PASS" : "SHARED_RESTART_WAIT_READY"), false);
                        return done ? 1 : 0;
                    } catch (Exception failure) {
                        failure.printStackTrace();
                        ctx.getSource().sendFailure(net.minecraft.network.chat.Component.literal("SHARED_RESTART_VERIFY_FAIL " + failure));
                        return 0;
                    }
                }));
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("validate-shared-restart-retry")
                .requires(source -> source.hasPermission(2)).executes(ctx -> {
                    try {
                        boolean done = restartVerify(ctx.getSource().getServer().overworld(), true);
                        ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal(
                                done ? "SHARED_RESTART_VERIFY_PASS" : "SHARED_RESTART_WAIT_READY"), false);
                        return done ? 1 : 0;
                    } catch (Exception failure) {
                        failure.printStackTrace();
                        ctx.getSource().sendFailure(net.minecraft.network.chat.Component.literal("SHARED_RESTART_VERIFY_FAIL " + failure));
                        return 0;
                    }
                }));
    }

    private enum DropControl { NONE, CANCEL, REPLACE }
    private static DropControl dropControl = DropControl.NONE;
    private static Visitor controlled;
    @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void controlDrops(net.minecraftforge.event.entity.living.LivingDropsEvent event) {
        if (event.getEntity() != controlled) return;
        if (dropControl == DropControl.CANCEL) event.setCanceled(true);
        if (dropControl == DropControl.REPLACE) {
            event.getDrops().clear();
            var item = new ItemStack(Items.GOLD_INGOT, 7);
            item.getOrCreateTag().putString("FixtureExactPayload", "late");
            event.getDrops().add(new ItemEntity(controlled.level(), controlled.getX(), controlled.getY(),
                    controlled.getZ(), item));
        }
    }
    private static CompoundTag claims(Visitor p) {
        return p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
                .getCompound("MaidWeaponInteriorDeathClaims").getCompound("Claims");
    }
    private static void mainHandKey(Visitor p) {
        for (int i = 0; i < p.getInventory().items.size(); i++) {
            if (!(p.getInventory().getItem(i).getItem() instanceof com.maidweapon.forge.item.ContractInteriorKeyItem)) continue;
            p.getInventory().selected = i;
            return;
        }
        throw new IllegalStateException("Fixture key missing");
    }

    public static void run(ServerLevel world) throws Exception {
        require(TlmEntityAdapter.maidClass() != null, "requires real TLM");
        var p = new Visitor(world, UUID.randomUUID());
        var spawn = world.getSharedSpawnPos();
        p.moveTo(spawn.getX() + .5, Math.max(80, spawn.getY()) + 3, spawn.getZ() + .5, 0, 0);
        var start = p.position();
        var keyStack = new ItemStack(ModItems.CONTRACT_INTERIOR_KEY.get());
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, keyStack);
        ItemStack a = contract(p), b = contract(p);
        String aBinding = ContractCarrierData.getBindingId(a), bBinding = ContractCarrierData.getBindingId(b);
        String aMaid = ContractCarrierData.getBoundMaidUUID(a), bMaid = ContractCarrierData.getBoundMaidUUID(b);
        p.getInventory().setItem(1, a);
        p.getInventory().setItem(2, b);
        a.getOrCreateTag().putString("FixtureUnrelated", "keep");
        require(IntrinsicSpiritApi.ensureIntrinsicSpirit(p, a, "blade_tetra:akatsuki", "Fixture intrinsic"),
                "native archived intrinsic creation");
        var intrinsic = SharedInteriorChannels.channels(a).stream().filter(c -> !c.active()).findFirst().orElseThrow();
        String cMaid = intrinsic.data().getString("MaidUUID");
        String cBinding = intrinsic.data().getString("MaidBindingId");
        var saved = ContractInteriorSavedData.get(world.getServer());
        require(saved.chooseTerrain(aBinding, "bamboo_grove"), "old private terrain choice");
        var privatePlot = saved.find(aBinding);
        var interior = world.getServer().getLevel(ContractInteriorService.INTERIOR_LEVEL);
        BlockPos oldOrigin = ContractInteriorService.origin(privatePlot);
        ContractInteriorTerrainBuilder.ensureGenerated(interior, oldOrigin,
                new ContractInteriorProfile(1, 1), saved, aBinding);
        var oldBuild = oldOrigin.offset(1, 2, 1);
        interior.setBlockAndUpdate(oldBuild, Blocks.DIAMOND_BLOCK.defaultBlockState());

        // Another maid is manifested before shared entry: reject the entire cohort.
        require(ContractLifecycleService.manifest(p, b, false), "external live fixture");
        require(!key(p) && p.level() == world && ContractCarrierData.hasMaidEntityData(a),
                "one live carried maid rejects whole cohort");
        require(ContractLifecycleService.capture(p, world.getEntity(UUID.fromString(bMaid)), b, false),
                "recall original before entry");
        require(key(p) && p.level() == world, "key alone first prompts shared choice");
        require(ContractInteriorSelectionService.chooseSharedAndEnter(p, "plains_garden"), "shared choice enters");
        var shared = saved.findShared(p.getUUID());
        require(p.level() == interior && shared != null && shared.generatedStage() == 5 && privatePlot.index() != shared.index(),
                "full-size distinct persisted plot");
        for (String id : List.of(aMaid, bMaid, cMaid)) require(interior.getEntity(UUID.fromString(id)) != null,
                "actual resident " + id);
        require(!ContractCarrierData.hasMaidEntityData(a) && !ContractCarrierData.hasMaidEntityData(b)
                && !MaidEntityDataCodec.hasData(SharedInteriorChannels.channels(a).get(1).data()),
                "no duplicate stored snapshot while residents live");
        require(shared.sharedRoster().size() == 3, "three exact roster records");
        require(aBinding.equals(ContractCarrierData.getBindingId(a)) && !a.getTag().contains(SharedInteriorChannels.PROJECTION),
                "external selection restored while intrinsic resident is live");
        require(interior.getBlockState(oldBuild).is(Blocks.DIAMOND_BLOCK) && privatePlot.generatedStage() == 1,
                "existing private plot and build unchanged");
        var reloaded = ContractInteriorSavedData.load(saved.save(new CompoundTag()));
        require(reloaded.findShared(p.getUUID()).sharedRoster().equals(shared.sharedRoster())
                && reloaded.find(aBinding).index() == privatePlot.index()
                && reloaded.findShared(p.getUUID()).index() == shared.index(),
                "native NBT persisted roster round trip");

        // Simulate the original second contract dropped/moved: it must not be replaced.
        p.getInventory().setItem(2, ItemStack.EMPTY);
        require(!key(p) && p.level() == interior && shared.sharedRoster().size() == 1,
                "partial recall holds player and missing exact roster");
        require(interior.getEntity(UUID.fromString(bMaid)) != null && !ContractCarrierData.hasMaidEntityData(b),
                "missing carrier retains only original live maid");
        p.getInventory().setItem(2, b);
        require(key(p) && p.level() == world && p.position().distanceTo(start) < .01, "retry exact return");
        require(ContractCarrierData.hasMaidEntityData(a) && ContractCarrierData.hasMaidEntityData(b)
                && SharedInteriorChannels.channels(a).stream().anyMatch(c -> cBinding.equals(c.data().getString("MaidBindingId"))
                    && cMaid.equals(c.data().getString("MaidUUID")) && MaidEntityDataCodec.hasData(c.data())),
                "all exact original channels restored");
        require(aBinding.equals(ContractCarrierData.getBindingId(a))
                && bBinding.equals(ContractCarrierData.getBindingId(b))
                && "keep".equals(a.getTag().getString("FixtureUnrelated")) && shared.sharedRoster().isEmpty(),
                "binding and unrelated item state retained");

        // Real old private key path remains separate even with the new shared home.
        p.setItemInHand(InteractionHand.OFF_HAND, a);
        p.getInventory().setItem(1, ItemStack.EMPTY);
        require(key(p) && p.level() == interior
                && ContractInteriorService.activeReturnBinding(p).equals(aBinding)
                && interior.getEntity(UUID.fromString(cMaid)) == null, "valid dual wield selects exact private channel");
        require(key(p) && p.level() == world, "old private exit");

        death(world, interior);
        System.out.println("SHARED_INTERIOR_NATIVE_PASS 3 residents / 2 carriers / missing carrier retry / legacy plot / native drop event + claim");
    }

    private static void death(ServerLevel world, ServerLevel interior) {
        var p = new Visitor(interior, UUID.randomUUID());
        p.moveTo(0, 82, 0, 0, 0);
        var rules = interior.getGameRules();
        boolean originalKeep = rules.getBoolean(GameRules.RULE_KEEPINVENTORY);
        try {
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, world.getServer());
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
            p.nativeDeath();
            require(p.getInventory().getItem(0).getCount() == 2 && claims(p).isEmpty(),
                    "real keepInventory death retains items and creates no claim");
            p.setHealth(20);
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(false, world.getServer());
            controlled = p;
            dropControl = DropControl.CANCEL;
            p.nativeDeath();
            require(p.getInventory().getItem(0).isEmpty() && claims(p).isEmpty(),
                    "cancelled real drops are not escrowed");
            p.setHealth(20);
            dropControl = DropControl.NONE;
            var named = new ItemStack(Items.DIAMOND, 4);
            named.getOrCreateTag().putString("FixtureExactPayload", "named");
            p.getInventory().setItem(0, named);
            p.nativeDeath();
            require(p.getInventory().getItem(0).isEmpty() && claims(p).getAllKeys().size() == 1,
                    "native inventory emission removed four diamonds, owner claim only");
            UUID first = UUID.fromString(claims(p).getAllKeys().iterator().next());
            p.setHealth(20);
            dropControl = DropControl.REPLACE;
            p.getInventory().setItem(0, new ItemStack(Items.EMERALD, 11));
            p.nativeDeath();
            require(p.getInventory().getItem(0).isEmpty() && claims(p).getAllKeys().size() == 2,
                    "second actual death adds only final modified drop");
            UUID second = claims(p).getAllKeys().stream().map(UUID::fromString)
                    .filter(id -> !id.equals(first)).findFirst().orElseThrow();
            p.setHealth(20);
            for (int i = 0; i < p.getInventory().items.size(); i++)
                p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            require(ContractInteriorDeathRecovery.claim(p, first) == 0, "full bag refuses delivery");
            p.getInventory().setItem(0, ItemStack.EMPTY);
            require(ContractInteriorDeathRecovery.claim(p, first) == 1
                    && p.getInventory().getItem(0).getCount() == 4
                    && "named".equals(p.getInventory().getItem(0).getTag().getString("FixtureExactPayload")),
                    "exact real dropped item including NBT");
            p.getInventory().setItem(1, ItemStack.EMPTY);
            require(ContractInteriorDeathRecovery.claim(p, second) == 1
                    && p.getInventory().getItem(1).is(Items.GOLD_INGOT)
                    && p.getInventory().getItem(1).getCount() == 7
                    && "late".equals(p.getInventory().getItem(1).getTag().getString("FixtureExactPayload")),
                    "late modified final collection is only authority");
            require(p.getInventory().countItem(Items.EMERALD) == 0
                    && ContractInteriorDeathRecovery.claim(p, first) == 0
                    && ContractInteriorDeathRecovery.claim(p, second) == 0, "no original replaced payload or claim replay");
        } finally {
            controlled = null; dropControl = DropControl.NONE;
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(originalKeep, world.getServer());
        }
    }

    private static final UUID RESTART_OWNER = UUID.fromString("7d899a0a-6c8a-4ec7-b2ba-7c639f1c54aa");

    private static void restartPrepare(ServerLevel world) throws Exception {
        var p = new Visitor(world, RESTART_OWNER);
        var spawn = world.getSharedSpawnPos();
        p.moveTo(spawn.getX() + .5, Math.max(80, spawn.getY()) + 3, spawn.getZ() + .5, 0, 0);
        var saved = ContractInteriorSavedData.get(world.getServer());
        require(saved.findShared(RESTART_OWNER) == null, "restart fixture requires new owner in disposable world");
        p.getInventory().setItem(0, new ItemStack(ModItems.CONTRACT_INTERIOR_KEY.get()));
        p.getInventory().setItem(1, contract(p));
        p.getInventory().setItem(2, new ItemStack(Items.EMERALD, 4));
        require(key(p) && ContractInteriorSelectionService.chooseSharedAndEnter(p, "plains_garden"),
                "restart fixture real key enter");
        var plot = saved.findShared(RESTART_OWNER);
        var interior = p.serverLevel();
        var row = (CompoundTag) plot.sharedRoster().get(0);
        UUID maidId = UUID.fromString(row.getString("Maid"));
        Entity resident = interior.getEntity(maidId);
        require(resident != null, "native resident present");
        var chest = ContractInteriorService.origin(plot).offset(2, 0, 2);
        interior.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var container = (net.minecraft.world.level.block.entity.ChestBlockEntity) interior.getBlockEntity(chest);
        // Physical original weapon leaves player inventory; no copy, chest serves as the user's missing carrier.
        container.setItem(0, p.getInventory().removeItemNoUpdate(1));
        container.setChanged();
        // Headless fake player never opens a native player chunk ticket. Keep these two
        // fixture chunks loaded over the restart; production still issues no persistent ticket.
        interior.setChunkForced(chest.getX() >> 4, chest.getZ() >> 4, true);
        interior.setChunkForced(resident.blockPosition().getX() >> 4, resident.blockPosition().getZ() >> 4, true);
        var rules = interior.getGameRules();
        boolean original = rules.getBoolean(GameRules.RULE_KEEPINVENTORY);
        try {
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(false, world.getServer());
            p.nativeDeath();
            require(plot.sharedRoster().size() == 1 && interior.getEntity(maidId) == resident
                    && claims(p).getAllKeys().size() == 1 && p.getInventory().isEmpty(),
                    "death before native drops keeps missing resident and actual claim");
            p.setHealth(20);
            p.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 3));
            p.nativeDeath();
            require(claims(p).getAllKeys().size() == 2 && p.getInventory().isEmpty(),
                    "two durable native death claims before restart");
        } finally {
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(original, world.getServer());
        }
        System.out.println("SHARED_RESTART_PREPARED roster=1 claims=2 ... stop server normally");
    }

    private static Visitor waitingVisitor;

    private static boolean restartVerify(ServerLevel world, boolean previouslyClaimed) throws Exception {
        var saved = ContractInteriorSavedData.get(world.getServer());
        var plot = saved.findShared(RESTART_OWNER);
        require(plot != null && plot.sharedRoster().size() == 1, "unresolved roster loaded from disk");
        if (waitingVisitor == null) {
            var p = new Visitor(world, RESTART_OWNER);
            var field = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(
                    net.minecraft.server.players.PlayerList.class, "f_11204_");
            var store = (net.minecraft.world.level.storage.PlayerDataStorage) field.get(world.getServer().getPlayerList());
            require(store.load(p) != null, "actual owner player file");
            if (previouslyClaimed) {
                // This command verifies a known prior claim delivery interrupted by asynchronous
                // chunk readiness. It must not recreate claims or add substitute items.
                require(claims(p).isEmpty() && p.getInventory().countItem(Items.EMERALD) == 4
                        && p.getInventory().countItem(Items.GOLD_INGOT) == 3,
                        "previously verified post-claim inventory persists with no remaining claims");
            } else {
                require(claims(p).getAllKeys().size() == 2 && p.getInventory().isEmpty(),
                        "actual native player file with two unresolved claims");
            }
            p.setHealth(20);
            p.setServerLevel(world);
            var spawn = world.getSharedSpawnPos();
            p.moveTo(spawn.getX() + .5, Math.max(80, spawn.getY()) + 3, spawn.getZ() + .5, 0, 0);
            for (String id : List.copyOf(claims(p).getAllKeys()))
                require(ContractInteriorDeathRecovery.claim(p, UUID.fromString(id)) == 1, "durable claim after restart");
            require(claims(p).isEmpty() && p.getInventory().countItem(Items.EMERALD) == 4
                    && p.getInventory().countItem(Items.GOLD_INGOT) == 3, "no replay or loss on restart claim");
            mainHandKey(p);
            require(key(p) && p.level().dimension().equals(ContractInteriorService.INTERIOR_LEVEL),
                    "recovery-only key visit after restart");
            waitingVisitor = p;
        }
        var p = waitingVisitor;
        var interior = p.serverLevel();
        var row = (CompoundTag) plot.sharedRoster().get(0);
        UUID maidId = UUID.fromString(row.getString("Maid"));
        Entity resident = interior.getEntity(maidId);
        if (resident == null) {
            // Let the actual native entity section loader run between commands. No recreated
            // entities, no relaxed UUID assertion, no scans beyond the known plot.
            SharedInteriorService.prepareRecallReadiness(p);
            return false;
        }
        var chest = ContractInteriorService.origin(plot).offset(2, 0, 2);
        var container = (net.minecraft.world.level.block.entity.ChestBlockEntity) interior.getBlockEntity(chest);
        var carrier = container.removeItemNoUpdate(0);
        container.setChanged();
        require(row.getString("Binding").equals(ContractCarrierData.getBindingId(carrier))
                && !ContractCarrierData.hasMaidEntityData(carrier), "exact original missing carrier retrieved");
        p.getInventory().setItem(p.getInventory().getFreeSlot(), carrier);
        require(key(p) && p.level() == world && plot.sharedRoster().isEmpty()
                && resident.isRemoved() && ContractCarrierData.hasMaidEntityData(carrier)
                && maidId.toString().equals(ContractCarrierData.getBoundMaidUUID(carrier)),
                "same original resident captured into original weapon after restart");
        interior.setChunkForced(chest.getX() >> 4, chest.getZ() >> 4, false);
        interior.setChunkForced(resident.blockPosition().getX() >> 4, resident.blockPosition().getZ() >> 4, false);
        waitingVisitor = null;
        System.out.println("SHARED_RESTART_VERIFY_PASS exact maid/binding/2 actual death claims");
        return true;
    }
}
