package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.storage.NativeChannelService;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.interact;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;

/** Uses the real integrated host, native stand and journal. The fight is driven by the existing controlled fixture. */
final class BlackFoxIntegratedClaimVerification {
    private static final String WORLD = "CBHostClaimFixture";
    private static final String FLAG = "contractblade.hostClaimVerify";
    private static final String FILE = "cb-host-claim-fixture.dat";

    static boolean fixture(ServerPlayer owner) {
        var server = owner.getServer();
        return (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag(FLAG)) && server != null && server.isSameThread() && !server.isDedicatedServer()
                && server.isSingleplayerOwner(owner.getGameProfile()) && WORLD.equals(server.getWorldData().getLevelName());
    }

    static void register(RegisterCommandsEvent event) {
        if (!(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag(FLAG))) return;
        event.getDispatcher().register(Commands.literal("contractportverifyhostclaim")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("prepare").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"prepare")))
                .then(Commands.literal("stand").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"claim-stand-durable")))
                .then(Commands.literal("player").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"claim-player-durable")))
                .then(Commands.literal("recover").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"recover"))));
    }

    private static int run(ServerPlayer owner, String step) {
        if (!fixture(owner)) return 0;
        try {
            var path = owner.getServer().getWorldPath(LevelResource.ROOT).resolve(FILE);
            if ("prepare".equals(step)) return prepare(owner,path);
            return checkOrClaim(owner,path,step);
        } catch (Exception failure) {
            LogUtils.getLogger().error("NATIVE_BLACK_HOST_CLAIM_FAIL {}: {}",step,failure.getMessage(),failure);
            return 0;
        }
    }

    private static int prepare(ServerPlayer owner, Path path) throws Exception {
        require(Files.notExists(path) && BlackFoxChallengeLifecycle.admissionEnabled() && !owner.isCreative(),
                "fresh survival fixture with the experimental feature");
        var level = owner.serverLevel();
        var server = level.getServer();
        var stand = placeOfferings(owner);
        var original = stand.getItem().copy();
        var stranger = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ClaimBystander"));
        owner.connection.teleport(stand.getX()+1,stand.getY(),stand.getZ(),0,0);
        var origin = FoxChallengeArena.origin(FoxChallengeSavedData.get(server).durableCell(server,owner.getUUID()));
        var point = new BlackFoxReturnPoint(level.dimension(),owner.getX(),owner.getY(),owner.getZ(),0,0,origin);
        var expected = new CompoundTag();
        expected.putUUID("owner",owner.getUUID());
        expected.putUUID("stand",stand.getUUID());
        expected.putLong("anchor",stand.getPos().asLong());
        expected.put("blade",original.save(level.registryAccess()));
        // No injected outcome: reuse the existing real boss/final-core victory settlement.
        NativeBlackVictoryVerification.prepare(owner,stranger,stand,original,expected,point,path);
        require(NativeBlackFoxEscrow.isHomeCarrier(stand.getItem()),"settled original awaits collection");
        owner.getInventory().setItem(2,owner.getMainHandItem());
        owner.getInventory().setItem(1,new ItemStack(Items.STICK,17));
        owner.getInventory().setItem(0,ItemStack.EMPTY);
        owner.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        BlackFoxPlayerCheckpoint.confirm(owner);
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_CLAIM_READY");
        return 1;
    }

    /** Authored stand coordinates and native offering, shared by the integrated trial fixtures only. */
    static BladeStandEntity placeOfferings(ServerPlayer owner) {
        require(fixture(owner),"explicit integrated fixture");
        var level = owner.serverLevel();
        var anchor = new BlockPos(owner.blockPosition().getX(),210,owner.blockPosition().getZ());
        var whitePos = anchor.subtract(NativeShrineRitualSites.BLACK_STAND).offset(NativeShrineRitualSites.WHITE_STAND);
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("slashblade:bladestand_2"));
        require(item != Items.AIR,"native blade stand type");
        for (var at : new BlockPos[]{anchor,whitePos}) {
            level.getChunkAt(at);
            var chunk = new ChunkPos(at);
            level.setChunkForced(chunk.x,chunk.z,true);
            level.setBlockAndUpdate(at.below(),Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(at.east().below(),Blocks.STONE.defaultBlockState());
        }
        var white = BladeStandEntity.createInstanceFromPos(level,whitePos,Direction.NORTH,item);
        white.addTag(NativeShrineOffering.STAND_TAG);
        white.setItem(NativeSlashBladeSupport.newWhite(level.registryAccess()));
        require(level.addFreshEntity(white),"publish White Fox stand");
        var donor = NativeSlashBladeSupport.newWhite(level.registryAccess());
        BladeStateAccess.of(donor).orElseThrow().setKillCount(MaidWeaponConfig.SHRINE_WHITE_FOX_KILLS.get());
        owner.getInventory().clearContent(); // Only the explicitly named, fresh disposable test world.
        owner.getInventory().selected = 0;
        owner.setItemInHand(InteractionHand.OFF_HAND,donor);
        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CAKE));
        interact(owner,white);
        interact(owner,white);
        require(NativeBlackFoxEscrow.whiteEligible(owner,owner.getMainHandItem()),"real White Fox offering");

        var stand = BladeStandEntity.createInstanceFromPos(level,anchor,Direction.NORTH,item);
        var original = NativeSlashBladeSupport.newBlack(level.registryAccess());
        original.set(DataComponents.CUSTOM_NAME,Component.literal("Integrated fixture original"));
        stand.setItem(original.copy());
        require(level.addFreshEntity(stand),"publish Black Fox stand");
        return stand;
    }

    private static int checkOrClaim(ServerPlayer owner, Path path,String step) throws Exception {
        var info = NbtIo.readCompressed(path,NbtAccounter.create(2L*1024*1024));
        require(owner.getUUID().equals(info.getUUID("owner")),"same connected host");
        var level = owner.serverLevel();
        var anchor = BlockPos.of(info.getLong("anchor"));
        if (!level.areEntitiesLoaded(ChunkPos.asLong(anchor))) return 0;
        require(level.getEntity(info.getUUID("stand")) instanceof BladeStandEntity,"original stand loaded");
        var stand = (BladeStandEntity)level.getEntity(info.getUUID("stand"));
        var server = owner.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        if (!"recover".equals(step)) {
            info.putString("host_boundary",step);
            NativeBlackEscrowCrashVerification.saveFixture(path,info);
            NativeBlackEscrowCrashVerification.armHost(owner,step);
            interact(owner,stand);
            throw new IllegalStateException("Claim did not hit its requested abrupt exit");
        }
        var original = ItemStack.parse(level.registryAccess(),info.getCompound("blade")).orElseThrow();
        var ref = BlackFoxVictoryCapture.reference(owner.getUUID(),stand.getUUID(),info.getUUID("victory_operation"));
        var delivery = BlackFoxVictoryCapture.carrier(stand.getUUID(),ref,original);
        BladeStateAccess.of(delivery).orElseThrow().setSlashArtsKey(com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.ABILITY);
        interact(owner,stand); // Uses the normal protected-stand event if login did not already recover it.
        require(escrow.playerClaimed(owner.getUUID()) && stand.getItem().isEmpty(),"same handoff completed");
        require(NativeBlackFoxEscrow.samePlayerDelivery(owner.getInventory().getItem(0),delivery)
                && owner.getInventory().getItem(0).getCount()==1
                && owner.getInventory().getItem(1).is(Items.STICK) && owner.getInventory().getItem(1).getCount()==17
                && ref.equals(NativeChannelService.selected(server,owner.getUUID(),owner.getInventory().getItem(0))),
                "same original and SA in native inventory; neighboring stack intact");
        var changed = delivery.copy();
        changed.set(DataComponents.CUSTOM_NAME,Component.literal("Wrong durable item"));
        require(!NativeBlackFoxEscrow.samePlayerDelivery(owner.getInventory().getItem(0),changed),
                "unrelated durable component must not be ignored");
        require(!escrow.pickup(owner,stand,false,true),"no second claim");
        int carriers = 0;
        for (int i=0;i<owner.getInventory().getContainerSize();i++)
            if (NativeBlackFoxEscrow.isHomeCarrier(owner.getInventory().getItem(i))) carriers++;
        require(carriers==1,"exactly one Black Fox blade");
        BlackFoxPlayerCheckpoint.confirm(owner);
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_CLAIM_PASS {}",info.getString("host_boundary"));
        return 1;
    }

    private BlackFoxIntegratedClaimVerification() { }
}
