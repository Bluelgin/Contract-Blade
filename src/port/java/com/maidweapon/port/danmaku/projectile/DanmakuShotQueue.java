package com.maidweapon.port.danmaku.projectile;

import com.github.tartaricacid.touhoulittlemaid.entity.projectile.DanmakuColor;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.DanmakuType;
import com.maidweapon.port.api.danmaku.DanmakuRuntimeApi;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/**
 * Server-only staggered TLM shots. Two-tick spacing makes independent damage
 * meaningful without global iframe changes or frame-time burst spam.
 * All deferred shots re-check the *original* maid authorization before spawning.
 */
public final class DanmakuShotQueue {
    private record Shot(String maid, ResourceKey<Level> dimension, long tick,
                        Vec3 position, Vec3 direction, float speed,
                        DanmakuColor color, DanmakuType shape, UUID volley,
                        UUID target, int homingTicks, double rearSide) {}
    private static final Map<UUID, List<Shot>> QUEUED = new HashMap<>();
    private static int pendingGlobal;

    public static int pending(ServerPlayer player) {
        return QUEUED.getOrDefault(player.getUUID(), List.of()).size();
    }

    public static boolean canCast(ServerPlayer player, int count) {
        if (pendingGlobal + count > DanmakuRuntimeApi.maximumGlobalQueue()) return false;
        int active = countActive(player);
        return DanmakuRuntimeApi.canAllocate(active, pending(player), count);
    }

    public static void schedule(ServerPlayer owner, Vec3 position, Vec3 direction,
                                float speed, DanmakuColor color, DanmakuType type,
                                UUID volley, LivingEntity target, int homingTicks,
                                int delay) {
        schedule(owner, position, direction, speed, color, type, volley, target, homingTicks, delay, Double.NaN);
    }
    public static void schedule(ServerPlayer owner, Vec3 position, Vec3 direction,
                                float speed, DanmakuColor color, DanmakuType type,
                                UUID volley, LivingEntity target, int homingTicks,
                                int delay, double rearSide) {
        if (owner.level().isClientSide || volley == null || !Float.isFinite(speed)
                || speed <= 0 || direction.lengthSqr() < .00001 || delay < 0 || delay > 80) return;
        var context = DanmakuRuntimeApi.authorizedMaid(owner);
        if (context == null || pending(owner) >= DanmakuRuntimeApi.maximumOwnerQueue()
                || pendingGlobal >= DanmakuRuntimeApi.maximumGlobalQueue()) return;
        var shot = new Shot(context, owner.level().dimension(),
                owner.level().getGameTime() + delay, position, direction.normalize(),
                speed, color, type, volley, target == null ? null : target.getUUID(),
                Math.max(0, homingTicks), rearSide);
        if (delay == 0) { fire(owner, shot, context); return; }
        QUEUED.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>()).add(shot);
        pendingGlobal++;
    }

    public static void playerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer owner)) return;
        tickOwner(owner);
    }
    public static void tickOwner(ServerPlayer owner){
        List<Shot> waiting = QUEUED.get(owner.getUUID());
        if (waiting == null) return;
        var authorization = DanmakuRuntimeApi.authorizedMaid(owner);
        String maid = authorization;
        long now = owner.level().getGameTime();
        int fired = 0;
        Iterator<Shot> iterator = waiting.iterator();
        while (iterator.hasNext()) {
            Shot shot = iterator.next();
            if (maid == null || !maid.equals(shot.maid)
                    || !owner.level().dimension().equals(shot.dimension)) {
                iterator.remove();
                pendingGlobal--; continue;
            }
            if (now < shot.tick) continue;
            if (fired >= 8) break;
            iterator.remove();
            pendingGlobal--;
            fire(owner, shot, maid);
            fired++;
        }
        if (waiting.isEmpty()) QUEUED.remove(owner.getUUID());
    }

    private static void fire(ServerPlayer owner, Shot shot, String maid) {
        if (!owner.isAlive() || !owner.level().dimension().equals(shot.dimension)
                || countActive(owner) >= DanmakuRuntimeApi.maximumActiveOwner()) return;
        var context = DanmakuRuntimeApi.authorizedMaid(owner);
        if (context == null || !maid.equals(context)) return;
        if(!owner.serverLevel().hasChunkAt(net.minecraft.core.BlockPos.containing(shot.position)))return;
        var bullet = new ContractDanmakuProjectile(owner.serverLevel(), owner);
        Vec3 origin = Double.isFinite(shot.rearSide)
                ? DanmakuLaunchGeometry.launch(owner, shot.rearSide, .60)
                : shot.position;
        bullet.setPos(origin.x, origin.y, origin.z);
        bullet.setColor(shot.color);
        bullet.setDanmakuType(shot.shape);
        bullet.setDamage(0);
        bullet.setVolley(shot.volley);
        bullet.bindContractMaid(maid);
        bullet.setGravityVelocity(0);
        bullet.shoot(shot.direction.x, shot.direction.y, shot.direction.z, shot.speed, 0);
        if (shot.target != null && shot.homingTicks > 0)
            bullet.seek(shot.target, shot.homingTicks);
        int form = shot.shape == DanmakuType.BALL ? 1 : shot.shape == DanmakuType.PELLET ? 0
                : shot.color == DanmakuColor.LIGHT_GREEN ? 2 : 3;
        bullet.visualForm(form);
        if (owner.serverLevel().addFreshEntity(bullet)) {
            DanmakuActiveCounter.spawned(owner.getUUID(),
                    owner.level().dimension().location().toString(), owner.level().getGameTime());
            DanmakuRuntimeApi.projectileVisual(owner, bullet, form, false, bullet.position());
            if ((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.danmaku.acceptance")))
                org.slf4j.LoggerFactory.getLogger("MankaAcceptance").info(
                        "MANKA_SHOT owner={} volley={} form={} entity={} tick={} homingTicks={} target={}", owner.getUUID(),
                        shot.volley, form, bullet.getId(), owner.level().getGameTime(), shot.homingTicks, shot.target);
        }
    }

    private static int countActive(ServerPlayer owner) {
        UUID id = owner.getUUID();
        String dimension = owner.level().dimension().location().toString();
        long tick = owner.level().getGameTime();
        int cached = DanmakuActiveCounter.current(id, dimension, tick);
        if (cached >= 0) return cached;
        int count = owner.serverLevel().getEntitiesOfClass(ContractDanmakuProjectile.class,
                owner.getBoundingBox().inflate(48),
                p -> owner.equals(p.getOwner()) && !p.isRemoved()).size();
        DanmakuActiveCounter.record(id, dimension, tick, count);
        return count;
    }

    public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        remove(event.getEntity().getUUID());
    }
    public static void remove(UUID owner) {
        DanmakuActiveCounter.forget(owner);
        List<Shot> pending = QUEUED.remove(owner);
        if (pending != null) pendingGlobal -= pending.size();
    }
    public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        QUEUED.clear();
        DanmakuActiveCounter.clear();
        pendingGlobal = 0;
    }
    private DanmakuShotQueue() {}
}
