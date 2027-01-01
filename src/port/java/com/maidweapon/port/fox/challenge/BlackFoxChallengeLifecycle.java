package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;

import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Server-configured shrine sleep and rift entry with shared custody and return handling. */
final class BlackFoxChallengeLifecycle {
    private record Dream(BlockPos bed, Vec3 standing, float yaw, float pitch,
                         net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) { }
    private static final Map<ServerPlayer, Dream> DREAMS = new WeakHashMap<>();
    private static final java.util.Set<ServerPlayer> DEFEAT_PENDING =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());

    static boolean admissionEnabled() {
        return com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled() && NativeSlashBladeSupport.loaded() && BlackFoxServerConfig.SPEC.isLoaded()
                && BlackFoxServerConfig.CHALLENGE.get();
    }

    static void register() {
        BlackFoxVoidRitual.register();
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, BlackFoxChallengeLifecycle::prepare);
        bus.addListener(BlackFoxChallengeLifecycle::tick);
        bus.addListener(BlackFoxChallengeLifecycle::logout);
        bus.addListener(BlackFoxChallengeLifecycle::dimensionChanged);
        bus.addListener(EventPriority.LOWEST, BlackFoxChallengeLifecycle::defeat);
        bus.addListener(BlackFoxChallengeLifecycle::interact);
        bus.addListener(BlackFoxChallengeLifecycle::bucket);
        bus.addListener(BlackFoxChallengeLifecycle::protectBreak);
        bus.addListener(BlackFoxChallengeLifecycle::protectPlace);
        bus.addListener(BlackFoxChallengeLifecycle::protectExplosion);
        bus.addListener(BlackFoxChallengeLifecycle::commands);
    }

    private static void prepare(CanPlayerSleepEvent event) {
        ServerPlayer player = event.getEntity();
        DREAMS.remove(player);
        if (!admissionEnabled() || !BlackFoxServerConfig.SHRINE_SLEEP.get()
                || event.getProblem() != null || arena(player)
                || player.isCreative() || player.isSpectator()
                || eligibleStand(player, event.getPos()) == null) return;
        DEFEAT_PENDING.remove(player);
        DREAMS.put(player, new Dream(event.getPos().immutable(), player.position(),
                player.getYRot(), player.getXRot(), player.level().dimension()));
    }

    private static ItemFrame eligibleStand(ServerPlayer player, BlockPos bed) {
        // Don't take a guest's blade before the guest has a supported final handoff.
        if (!NativeBlackFoxEscrow.supportsClaim(player)) return null;
        var escrow = NativeBlackFoxEscrow.get(player.getServer());
        ItemFrame found = null;
        for (BlockPos pos : NativeShrineRitualSites.nearby(player.serverLevel(), bed)) {
            for (var stand : player.serverLevel().getEntitiesOfClass(ItemFrame.class, new AABB(pos).inflate(1),
                    frame -> frame.getPos().equals(pos) && escrow.canBegin(player, bed, frame))) {
                if (found != null) return null; // Ambiguous shrine data must not select another blade.
                found = stand;
            }
        }
        return found;
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (arena(player)) {
            DREAMS.remove(player);
            // An existing developer save must retain its return and escrow settlement route.
            if (!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()) {
                if (player.isAlive() && player.tickCount % 20 == 0) leave(player);
                return;
            }
            if (BlackFoxVoidRitual.isGuest(player) && !DEFEAT_PENDING.contains(player)) return;
            if (player.isAlive() && player.tickCount % 20 == 0
                    && (DEFEAT_PENDING.contains(player) || !BlackFoxEncounters.maintainTrial(player))
                    && leave(player) && DEFEAT_PENDING.remove(player)) {
                player.invulnerableTime = 40;
                player.sendSystemMessage(Component.translatable("maid_weapon.fox.challenge.failed"));
            }
            return;
        }
        if (player.tickCount % 20 == 0) {
            var escrow = NativeBlackFoxEscrow.get(player.getServer());
            if (escrow.pending(player.getUUID())) escrow.retry(player.getServer(), player.getUUID());
        }
        Dream dream = DREAMS.get(player);
        if (dream != null && (!admissionEnabled() || !BlackFoxServerConfig.SHRINE_SLEEP.get())) {
            DREAMS.remove(player);
            return;
        }
        if (dream == null) return;
        if (!dream.dimension.equals(player.level().dimension())
                || player.getSleepingPos().filter(dream.bed::equals).isEmpty()) {
            DREAMS.remove(player);
            return;
        }
        if (player.getSleepTimer() < 20) return;
        DREAMS.remove(player);
        ItemFrame stand = eligibleStand(player, dream.bed);
        if (stand == null) return;
        var server = player.getServer();
        try {
            int cell = FoxChallengeSavedData.get(server).cell(player.getUUID());
            var point = new BlackFoxReturnPoint(dream.dimension, dream.standing.x, dream.standing.y, dream.standing.z,
                    dream.yaw, dream.pitch, FoxChallengeArena.origin(cell));
            if (!BlackFoxChallengeTravel.enter(player, dream.bed, stand, point)) return;
            if (BlackFoxBossCompat.spawnTrial(player, point.arena()) == null) {
                leave(player);
                return;
            }
            player.sendSystemMessage(Component.translatable("maid_weapon.fox.challenge.entered"));
            player.sendSystemMessage(Component.translatable("maid_weapon.fox.challenge.leave"));
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Black Fox trial admission failed", failure);
            if (arena(player)) leave(player);
        }
    }

    private static boolean arena(ServerPlayer player) {
        return BlackFoxReturnPoint.ARENA.equals(player.level().dimension());
    }

    static boolean leave(ServerPlayer player) {
        if (!arena(player) || !player.isAlive()) return false;
        if (ownedPoint(player) == null) return BlackFoxVoidRitual.leaveGuest(player);
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            var maid = NativeChannelService.selectedLive(player.getServer(), player.getUUID(), stack);
            if (maid != null && maid.level() == player.level()
                    && !NativeCompanionService.recallRequested(player, stack, maid)) return false;
        }
        BlackFoxEncounters.stop(player);
        return BlackFoxChallengeTravel.returnToShrine(player);
    }

    private static BlackFoxReturnPoint ownedPoint(ServerPlayer player) {
        var server = player.getServer();
        var point = NativeBlackFoxEscrow.get(server).returnPoint(player.getUUID());
        return point != null && point.contains(player)
                && FoxChallengeSavedData.get(server).owns(player.getUUID(), point.arenaIndex()) ? point : null;
    }

    private static void defeat(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !arena(player) || (ownedPoint(player) == null && !BlackFoxVoidRitual.isGuest(player))
                || (BlackFoxEncounters.get(player) == null && !BlackFoxVoidRitual.inLiveParty(player) && !DEFEAT_PENDING.contains(player))) return;
        // Use the Forge nonlethal loss policy, but do not cross dimensions during a death callback.
        event.setCanceled(true);
        player.setHealth(Math.max(1, player.getMaxHealth() * .25f));
        player.clearFire();
        player.fallDistance = 0;
        player.invulnerableTime = 40;
        for (var effect : player.getActiveEffects().stream().map(instance -> instance.getEffect()).toList())
            if (effect.value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) player.removeEffect(effect);
        DEFEAT_PENDING.add(player);
    }

    private static void dimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DREAMS.remove(player);
        if (event.getFrom().equals(BlackFoxReturnPoint.ARENA) && !event.getTo().equals(BlackFoxReturnPoint.ARENA)) {
            var escrow = NativeBlackFoxEscrow.get(player.getServer());
            if (escrow.returnPoint(player.getUUID()) != null) escrow.settle(player.getServer(), player.getUUID());
        }
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DREAMS.remove(player);
            DEFEAT_PENDING.remove(player);
        }
        // RuntimeEvents retires the boss. Leave recovery to the player's next server tick, not logout transfer.
    }

    private static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !arena(player)) return;
        var point = NativeBlackFoxEscrow.get(player.getServer()).returnPoint(player.getUUID());
        if (point != null && point.contains(player) && event.getItemStack().isEmpty()
                && event.getPos().equals(FoxChallengeArena.returnLight(point.arena()))) {
            event.setCanceled(true);
            event.setCancellationResult(leave(player) ? InteractionResult.SUCCESS : InteractionResult.FAIL);
        } else if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof BedBlock
                || event.getItemStack().getItem() instanceof BucketItem) event.setCanceled(true);
    }

    private static void bucket(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && arena(player)
                && event.getItemStack().getItem() instanceof BucketItem) event.setCanceled(true);
    }

    private static void protectBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && level.dimension().equals(BlackFoxReturnPoint.ARENA)) event.setCanceled(true);
    }

    private static void protectPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && level.dimension().equals(BlackFoxReturnPoint.ARENA)) event.setCanceled(true);
    }

    private static void protectExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel().dimension().equals(BlackFoxReturnPoint.ARENA)) event.getAffectedBlocks().clear();
    }

    private static void commands(RegisterCommandsEvent event) {
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) BlackFoxHostCheckpointVerification.register(event);
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) BlackFoxIntegratedClaimVerification.register(event);
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) BlackFoxVisualVerification.register(event);
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) BlackFoxRitualHostVerification.register(event);
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) BlackFoxVoidVerification.register(event);
        event.getDispatcher().register(Commands.literal("foxchallenge")
                .then(Commands.literal("leave").executes(context ->
                        leave(context.getSource().getPlayerOrException()) ? 1 : 0)));
    }

    private BlackFoxChallengeLifecycle() { }
}
