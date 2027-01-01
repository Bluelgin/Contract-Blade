package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.interact;
import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Real connected owner; native sleep/transport/return/claim. Fight damage is accelerated, not a manual playthrough. */
final class BlackFoxRitualHostVerification {
    static void register(RegisterCommandsEvent event) {
        if (!(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.hostClaimVerify"))) return;
        event.getDispatcher().register(Commands.literal("contractportverifyhostritual")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("setup").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"setup")))
                .then(Commands.literal("sleep").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"sleep")))
                .then(Commands.literal("victory").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"victory")))
                .then(Commands.literal("collect").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"collect")))
                .then(Commands.literal("input").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"input")))
                .then(Commands.literal("reload").executes(ctx -> run(ctx.getSource().getPlayerOrException(),"reload"))));
    }

    private static int run(ServerPlayer owner,String action) {
        if (!BlackFoxIntegratedClaimVerification.fixture(owner) || !BlackFoxChallengeLifecycle.admissionEnabled()
                || owner.isCreative() || owner.isSpectator()) return 0;
        var path = owner.getServer().getWorldPath(LevelResource.ROOT).resolve("cb-host-ritual-fixture.dat");
        try {
            switch (action) {
                case "setup" -> setup(owner,path);
                case "sleep" -> sleep(owner,path);
                case "victory" -> victory(owner,path);
                case "collect" -> collect(owner,path);
                case "input" -> verifyInput(owner,path);
                case "reload" -> verifyReload(owner,path);
                default -> { return 0; }
            }
            return 1;
        } catch (Exception failure) {
            LogUtils.getLogger().error("NATIVE_BLACK_HOST_RITUAL_FAIL {}",action,failure);
            return 0;
        }
    }

    private static void setup(ServerPlayer owner,Path path) throws Exception {
        require(Files.notExists(path),"fresh disposable host ritual");
        var level = owner.serverLevel();
        var stand = BlackFoxIntegratedClaimVerification.placeOfferings(owner);
        var saved = new CompoundTag();
        saved.putUUID("owner",owner.getUUID());
        saved.putUUID("stand",stand.getUUID());
        saved.put("blade",stand.getItem().save(owner.registryAccess()));
        var foot = stand.getPos().east(3);
        var head = foot.north();
        level.setBlockAndUpdate(foot.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(head.below(),Blocks.STONE.defaultBlockState());
        var bed = Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
        level.setBlock(foot,bed.setValue(BedBlock.PART,BedPart.FOOT),2);
        level.setBlock(head,bed.setValue(BedBlock.PART,BedPart.HEAD),2);
        level.setDayTime(14000);
        var standing = foot.east();
        level.setBlockAndUpdate(standing.below(),Blocks.STONE.defaultBlockState());
        owner.connection.teleport(standing.getX()+.5,standing.getY(),standing.getZ()+.5,180,0);
        saved.putLong("bed",head.asLong());
        NativeBlackEscrowCrashVerification.saveFixture(path,saved);
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_SETUP");
    }

    private static void sleep(ServerPlayer owner,Path path) throws Exception {
        var saved = info(owner,path);
        var result = owner.startSleepInBed(BlockPos.of(saved.getLong("bed")));
        require(result.right().isPresent(),"actual survival bed sleep "+result.left());
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_SLEEP_ACCEPTED");
    }

    private static CompoundTag info(ServerPlayer owner,Path path) throws Exception {
        var info = NbtIo.readCompressed(path,NbtAccounter.create(2L*1024*1024));
        require(owner.getUUID().equals(info.getUUID("owner")),"same real host");
        return info;
    }

    private static void victory(ServerPlayer owner,Path path) throws Exception {
        var state = info(owner,path);
        var boss = BlackFoxEncounters.get(owner);
        require(boss != null && owner.level().dimension().equals(BlackFoxReturnPoint.ARENA)
                && NativeBlackFoxEscrow.get(owner.getServer()).pending(owner.getUUID()),
                "actual sleep opened owned arena with original blade reserved");
        var origin = boss.arenaOrigin();
        boss.combat().fight().start(BlackFoxFight.Skill.STAGGER);
        var hit = owner.damageSources().playerAttack(owner);
        require(boss.body().hurt(hit,2000) && boss.combat().fight().skill()==BlackFoxFight.Skill.DOOM,"lethal hit opened final core");
        var bounds = new AABB(Vec3.atLowerCornerOf(origin.offset(-24,0,-24)),
                Vec3.atLowerCornerOf(origin.offset(25,24,25)));
        var cores = owner.serverLevel().getEntitiesOfClass(BlackFoxCoreEntity.class,bounds,c->!c.isSeal()&&!c.isRemoved());
        require(cores.size()==1 && cores.getFirst().hurt(hit,2000) && BlackFoxEncounters.defeated(boss),
                "real connected owner destroyed final core");
        state.putBoolean("won",true);
        NativeBlackEscrowCrashVerification.saveFixture(path,state);
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_VICTORY");
    }

    private static void collect(ServerPlayer owner,Path path) throws Exception {
        var saved = info(owner,path);
        require(saved.getBoolean("won") && !owner.level().dimension().equals(BlackFoxReturnPoint.ARENA)
                && owner.serverLevel().getEntity(saved.getUUID("stand")) instanceof BladeStandEntity,
                "connected player returned to original shrine");
        var stand = (BladeStandEntity)owner.serverLevel().getEntity(saved.getUUID("stand"));
        var escrow = NativeBlackFoxEscrow.get(owner.getServer());
        int slot = owner.getInventory().getFreeSlot();
        require(slot >= 0 && NativeBlackFoxEscrow.isHomeCarrier(stand.getItem()),"unique recognized blade is ready");
        interact(owner,stand);
        var blade = owner.getInventory().getItem(slot);
        var original = ItemStack.parse(owner.registryAccess(),saved.getCompound("blade")).orElseThrow();
        require(escrow.playerClaimed(owner.getUUID()) && stand.getItem().isEmpty()
                && blade.getHoverName().equals(original.getHoverName()) && NativeBlackFoxSwordArt.entitled(owner,blade),
                "same original and accepted native art entitlement");
        require(slot < 9,"test fixture needs a hotbar slot");
        owner.getInventory().selected = slot;
        var art = BladeStateAccess.of(blade).orElseThrow();
        art.setProudSoulCount(100);
        NativeResonanceService.recoverStored(owner.getServer(),owner.getUUID(),blade,NativeRules.resonance().maximum());
        saved.putInt("claimed_slot",slot);
        NativeBlackEscrowCrashVerification.saveFixture(path,saved);
        if ((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.hostRitualInputVerify"))) {
            LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_INPUT_READY slot={}",slot);
            return;
        }
        require(NativeBlackFoxSwordArt.DEPLOY.equals(art.doChargeAction(owner,60))
                && NativeBlackFoxSwordArt.active(owner) && art.getProudSoulCount()==80,"native SA callback and spend from the original");
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_PASS: connected sleep, arena, original victory, return, claim and native SA");
        viewSwordCore(owner);
    }

    private static void verifyInput(ServerPlayer owner,Path path) throws Exception {
        var saved = info(owner,path);
        require((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.hostRitualInputVerify")),"explicit native-input fixture");
        require(NativeBlackFoxSwordArt.active(owner)
                && BladeStateAccess.of(owner.getInventory().getItem(saved.getInt("claimed_slot"))).orElseThrow().getProudSoulCount()==80,
                "real client release produced a formation and paid the expected souls");
        saved.putBoolean("key_verified",true);
        NativeBlackEscrowCrashVerification.saveFixture(path,saved);
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_INPUT_PASS: real client charge use/release packet, actual SA and one fee");
        viewSwordCore(owner);
    }

    private static void verifyReload(ServerPlayer owner,Path path) throws Exception {
        var saved = info(owner,path);
        var inventory = owner.getInventory();
        var blade = inventory.getItem(saved.getInt("claimed_slot"));
        var escrow = NativeBlackFoxEscrow.get(owner.getServer());
        var home = saved.getUUID("stand");
        var art = BladeStateAccess.of(blade).orElseThrow();
        long copies = java.util.stream.IntStream.range(0,inventory.getContainerSize())
                .filter(i -> home.equals(inventory.getItem(i).get(PortDataTypes.BLACK_FOX_HOME.get()))).count();
        require(saved.getBoolean("key_verified") && escrow.playerClaimed(owner.getUUID())
                && !NativeBlackFoxSwordArt.active(owner) && NativeBlackFoxSwordArt.entitled(owner,blade)
                && copies==1 && home.equals(blade.get(PortDataTypes.BLACK_FOX_HOME.get()))
                && BlackFoxSwordCoreGrowth.ABILITY.equals(art.getSlashArtsKey()) && art.getProudSoulCount()==80,
                "one exact original kept its art and paid fee, with no persisted formation");
        LogUtils.getLogger().info("NATIVE_BLACK_HOST_RITUAL_RELOAD_PASS");
    }

    private static void viewSwordCore(ServerPlayer owner) {
        if ((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.hostSwordCoreCapture")))
            owner.connection.teleport(owner.getX(),owner.getY(),owner.getZ(),0,-48);
    }

    private BlackFoxRitualHostVerification() { }
}
