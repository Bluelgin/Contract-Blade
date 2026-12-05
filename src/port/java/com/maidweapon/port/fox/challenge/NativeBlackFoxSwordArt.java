package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.domain.resonance.ResonanceRules.Payment;
import com.maidweapon.port.domain.resonance.SpiritCosts;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.resonance.ResonancePaymentWindow;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.*;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import mods.flammpfeil.slashblade.slasharts.SlashArts;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** First executable Sword Core increment. Native launch, collision and fees; no preview of missing Combo B. */
public final class NativeBlackFoxSwordArt {
    private static final ResourceLocation ID = BlackFoxSwordCoreGrowth.ABILITY;
    static final ResourceLocation DEPLOY = BlackFoxSwordCoreGrowth.id("sword_core_deploy");
    private static final ResourceLocation NONE = ResourceLocation.parse("slashblade:none");
    private static final ResourceLocation SWORD = ResourceLocation.parse("slashblade:abstract_summoned_sword");
    private static final String SHOT_TAG = "maid_weapon.black_fox_trial_shot";
    private static final int SOULS = 20;
    private static final Map<ServerPlayer, Release> RELEASES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Formation> CORES = new IdentityHashMap<>();
    private static final Map<Entity, Shot> SHOTS = new IdentityHashMap<>();
    private static final Map<ServerPlayer, ResonancePaymentWindow> WINDOWS = new WeakHashMap<>();

    private record Release(ItemStack blade, ContractReference ref, long tick, BlackFoxSwordCoreGrowth.Profile profile) { }
    private record Shot(Formation formation, UUID target, long expires) { }
    private static final class Formation {
        final ServerPlayer owner;
        final ContractReference ref;
        final long start;
        final ServerLevel level;
        final double power;
        final BlackFoxSwordCoreGrowth.Profile profile;
        final Set<Entity> shots = Collections.newSetFromMap(new IdentityHashMap<>());
        Vec3 centre;
        int lastBarrage = -100;

        Formation(ServerPlayer owner, Release release) {
            this.owner = owner;
            ref = release.ref;
            level = owner.serverLevel();
            start = level.getGameTime();
            profile = release.profile;
            var look = owner.getLookAngle();
            centre = profile.has(BlackFoxSwordCoreGrowth.FOLLOW) ? owner.position()
                    : owner.position().add(new Vec3(look.x, 0, look.z).normalize().scale(5));
            power = Math.max(4, Math.min(12,
                    com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.strength(release.blade) * .6));
        }
    }

    public static boolean entitled(ServerPlayer owner, ItemStack blade) {
        if (!com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded()
                || !NativeBlackFoxEscrow.isHomeCarrier(blade)
                || !NativeBlackFoxEscrow.permitsCarrier(owner.getServer(), owner.getUUID(), blade)) return false;
        var ref = NativeChannelService.selected(owner.getServer(), owner.getUUID(), blade);
        return ref != null && com.maidweapon.port.storage.NativeContractStore.get(owner.getServer())
                .originMatches(ref.maid(), Optional.of(BlackFoxVictoryCapture.ID));
    }

    static void register(IEventBus bus) {
        bus.addListener(NativeBlackFoxSwordArt::registerArt);
        var events = NeoForge.EVENT_BUS;
        events.addListener(NativeBlackFoxSwordArt::playerTick);
        if (Boolean.getBoolean("contractblade.shrineVerify")) events.addListener(NativeBlackSwordArtVerification::tick);
        events.addListener(EventPriority.HIGHEST, NativeBlackFoxSwordArt::joined);
        events.addListener(EventPriority.HIGHEST, NativeBlackFoxSwordArt::impact);
        events.addListener(EventPriority.HIGHEST, NativeBlackFoxSwordArt::protect);
        events.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                clear(player);
                WINDOWS.remove(player);
            }
        });
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) clear(player);
        });
        events.addListener((ServerStoppedEvent event) -> {
            for (var player : List.copyOf(CORES.keySet())) if (player.getServer() == event.getServer()) clear(player);
        });
    }

    private static void registerArt(RegisterEvent event) {
        if (event.getRegistryKey().equals(SlashArts.REGISTRY_KEY)) {
            // Charge only in the committed click callback. A native veto or rejected combo must be free.
            event.register(SlashArts.REGISTRY_KEY, ID, () -> new SlashArts(NativeBlackFoxSwordArt::choose)
                    .setComboStateJust(NativeBlackFoxSwordArt::choose)
                    .setComboStateSuper(NativeBlackFoxSwordArt::choose).setProudSoulCost(0));
        }
        if (event.getRegistryKey().equals(ComboState.REGISTRY_KEY)) {
            event.register(ComboState.REGISTRY_KEY, DEPLOY, () -> ComboState.Builder.newInstance()
                    .startAndEnd(0, 1).priority(-100)
                    .next(e -> NONE).nextOfTimeout(e -> NONE)
                    .clickAction(e -> { if (e instanceof ServerPlayer p) deploy(p); }).build());
        }
    }

    private static ResourceLocation choose(LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return NONE;
        RELEASES.remove(p);
        if (!BlackFoxChallengeLifecycle.experimental() && !Boolean.getBoolean("contractblade.shrineVerify")) return NONE;
        ItemStack blade = p.getMainHandItem();
        var ref = NativeChannelService.selected(p.getServer(), p.getUUID(), blade);
        var state = BladeStateAccess.of(blade).orElse(null);
        if (state == null || !ID.equals(state.getSlashArtsKey()) || ref == null || CORES.containsKey(p)
                || (!p.getAbilities().instabuild && state.getProudSoulCount() < SOULS)) return NONE;
        var profile = BlackFoxSwordCoreGrowth.ready(ContractAbilityProgressionService.query(p, blade, ID));
        if (profile == null) return NONE;
        RELEASES.put(p, new Release(blade, ref, p.level().getGameTime(), profile));
        return DEPLOY;
    }

    private static int cost(SpiritCosts.Action action) {
        return SpiritCosts.scaledPoints(NativeRules.resonance().maximum(), action.basisPoints);
    }

    private static boolean pay(ServerPlayer p, ItemStack blade, SpiritCosts.Action action) {
        var result = NativeResonanceService.payStored(p.getServer(), p.getUUID(), blade, cost(action),
                NativeResonanceService.newAttempt());
        return result == Payment.PAID || result == Payment.WAIVED;
    }

    private static void deploy(ServerPlayer p) {
        var release = RELEASES.remove(p);
        if (release == null || CORES.containsKey(p) || p.level().getGameTime() != release.tick
                || p.getMainHandItem() != release.blade || !p.isAlive() || p.isSpectator()
                || !release.ref.equals(NativeChannelService.selected(p.getServer(), p.getUUID(), release.blade))
                || !entitled(p, release.blade)) return;
        var state = BladeStateAccess.of(release.blade).orElse(null);
        if (state == null || state.isBroken() || state.isSealed() || !ID.equals(state.getSlashArtsKey())
                || (!p.getAbilities().instabuild && state.getProudSoulCount() < SOULS)) return;
        var core = new Formation(p, release);
        if (!pay(p, release.blade, SpiritCosts.Action.BLACK_SUMMON)) return;
        if (!p.getAbilities().instabuild) state.setProudSoulCount(state.getProudSoulCount() - SOULS);
        CORES.put(p, core);
    }

    private static ItemStack original(Formation core) {
        var p = core.owner;
        if (!p.isAlive() || p.isSpectator() || p.serverLevel() != core.level) return ItemStack.EMPTY;
        for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            ItemStack item = p.getInventory().getItem(slot);
            if (!NativeBlackFoxEscrow.isHomeCarrier(item)) continue;
            var ref = NativeChannelService.selected(p.getServer(), p.getUUID(), item);
            var state = BladeStateAccess.of(item).orElse(null);
            if (ref != null && ref.maid().equals(core.ref.maid()) && ref.binding().equals(core.ref.binding())
                    && entitled(p, item) && state != null && !state.isBroken() && !state.isSealed()
                    && ID.equals(state.getSlashArtsKey())) return item;
        }
        return ItemStack.EMPTY;
    }

    static boolean hostile(ServerPlayer player, LivingEntity target) {
        if (target == player || !target.isAlive() || target instanceof Player
                || target instanceof TamableAnimal || target.isAlliedTo(player) || player.isAlliedTo(target)
                || "touhou_little_maid".equals(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace()))
            return false;
        if (target instanceof NeutralMob neutral && !neutral.isAngryAt(player)) return false;
        return target instanceof Enemy || target instanceof Mob mob && mob.getTarget() == player;
    }

    private static void playerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    static void tick(ServerPlayer p) {
        var core = CORES.get(p);
        if (core == null) return;
        long now = core.level.getGameTime();
        long age = now - core.start;
        var blade = original(core);
        if (blade.isEmpty() || age >= BlackFoxSwordCoreTimeline.DURATION || age < 0
                || p.position().distanceToSqr(core.centre) > 64 * 64) {
            clear(p);
            return;
        }
        for (var entity : List.copyOf(core.shots)) {
            var shot = SHOTS.get(entity);
            if (shot == null || entity.isRemoved() || now >= shot.expires) remove(entity);
        }
        if (core.profile.has(BlackFoxSwordCoreGrowth.FOLLOW)) {
            var at = p.position();
            core.centre = core.centre.distanceToSqr(at) > 24 * 24 ? at
                    : new Vec3(core.centre.x + (at.x - core.centre.x) * .35, at.y,
                    core.centre.z + (at.z - core.centre.z) * .35);
        }
        var hub = core.centre.add(0, 7, 0);
        if (age % 5 == 0) core.level.sendParticles(ParticleTypes.WITCH,hub.x,hub.y,hub.z,4,.35,.2,.35,0);
        int interval = core.profile.count("barrage_interval",12);
        if (age < BlackFoxSwordCoreTimeline.DEPLOY || age - core.lastBarrage < interval) return;
        var radius = core.profile.barrageRadius();
        var targets = core.level.getEntitiesOfClass(LivingEntity.class, new AABB(core.centre,core.centre).inflate(radius),
                target -> hostile(p,target) && target.position().distanceToSqr(core.centre) <= radius * radius).stream()
                .sorted(Comparator.comparingDouble((LivingEntity t) -> t.position().distanceToSqr(core.centre))
                        .thenComparing(Entity::getUUID))
                .limit(core.profile.count("max_targets",8)).toList();
        if (targets.isEmpty()) return;
        core.lastBarrage = (int)age;
        int budget = core.profile.count("projectile_count",4);
        for (int i = 0; i < budget && core.shots.size() < 46; i++) {
            int cycle = (int)(age / interval) + i;
            var target = i % 2 == 0 ? targets.getFirst() : targets.get(cycle % targets.size());
            var from = hub.add(Math.cos(cycle * Math.PI / 3) * 2.4,0,Math.sin(cycle * Math.PI / 3) * 2.4);
            if (core.level.clip(new ClipContext(from, target.getEyePosition(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
            var kind = BuiltInRegistries.ENTITY_TYPE.getOptional(SWORD).orElse(null);
            if (kind == null || !(kind.create(core.level) instanceof EntityAbstractSummonedSword sword)) break;
            var aim = target.getEyePosition().subtract(from).normalize();
            sword.setOwner(p);
            sword.setPos(from);
            sword.setColor(0xB04CE5);
            sword.setDamage(core.power * core.profile.number("core_damage_multiplier",1) * .35);
            sword.setPierce((byte)0);
            sword.shoot(aim.x, aim.y, aim.z, 1.25f, 0);
            sword.addTag(SHOT_TAG);
            core.shots.add(sword);
            SHOTS.put(sword, new Shot(core,target.getUUID(),now+38));
            if (!core.level.addFreshEntity(sword)) {
                remove(sword);
                continue;
            }
            // Reuse Forge's 20-tick contract window: extra targets or projectiles never multiply upkeep.
            if (!WINDOWS.computeIfAbsent(p, ignored -> new ResonancePaymentWindow())
                    .pay(p.getServer().overworld().getGameTime(),20,
                            () -> pay(p,blade,SpiritCosts.Action.BLACK_UPKEEP))) {
                remove(sword);
                break;
            }
        }
    }

    private static boolean accepts(Shot shot, Entity entity) {
        return entity instanceof LivingEntity living && shot.target.equals(entity.getUUID())
                && CORES.get(shot.formation.owner) == shot.formation && entity.level() == shot.formation.level
                && !original(shot.formation).isEmpty() && hostile(shot.formation.owner,living);
    }

    private static void joined(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity().getTags().contains(SHOT_TAG)
                && !SHOTS.containsKey(event.getEntity())) event.setCanceled(true);
    }

    private static void impact(ProjectileImpactEvent event) {
        var shot = SHOTS.get(event.getProjectile());
        if (shot != null && event.getRayTraceResult() instanceof EntityHitResult hit && !accepts(shot, hit.getEntity())) {
            event.setCanceled(true);
            remove(event.getProjectile());
        }
    }

    private static void protect(LivingIncomingDamageEvent event) {
        var source = event.getSource().getDirectEntity();
        if (source != null && source.getTags().contains(SHOT_TAG)) {
            var shot = SHOTS.get(source);
            if (shot == null || !accepts(shot,event.getEntity())) event.setCanceled(true);
        }
    }

    static int shots(ServerPlayer p) { var core = CORES.get(p); return core == null ? 0 : core.shots.size(); }
    static boolean active(ServerPlayer p) { return CORES.containsKey(p); }
    static void clear(ServerPlayer p) {
        RELEASES.remove(p);
        var core = CORES.remove(p);
        if (core != null) for (var sword : List.copyOf(core.shots)) remove(sword);
    }

    private static void remove(Entity entity) {
        var shot = SHOTS.remove(entity);
        if (shot != null) shot.formation.shots.remove(entity);
        entity.discard();
    }

    private NativeBlackFoxSwordArt() { }
}
