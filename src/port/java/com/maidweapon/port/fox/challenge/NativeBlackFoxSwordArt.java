package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.fox.NativeFoxAttributes;
import com.maidweapon.port.domain.resonance.ResonanceRules.Payment;
import com.maidweapon.port.domain.resonance.SpiritCosts;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.resonance.ResonancePaymentWindow;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.*;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.entity.EntityDrive;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import mods.flammpfeil.slashblade.slasharts.SlashArts;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Player Sword Core: native charge, projectiles and B-combo callbacks with an owner-bound formation. */
public final class NativeBlackFoxSwordArt {
    private static final ResourceLocation ID = BlackFoxSwordCoreGrowth.ABILITY;
    static final ResourceLocation DEPLOY = BlackFoxSwordCoreGrowth.id("sword_core_deploy");
    static final ResourceLocation SWITCH = BlackFoxSwordCoreGrowth.id("sword_core_switch");
    static final ResourceLocation ATTACK = BlackFoxSwordCoreGrowth.id("black_fox_attack");
    private static final ResourceLocation NONE = ResourceLocation.parse("slashblade:none");
    private static final ResourceLocation SWORD = ResourceLocation.parse("slashblade:abstract_summoned_sword");
    private static final String SHOT_TAG = "maid_weapon.black_fox_trial_shot";
    private static final int SOULS = 20, SWITCH_SOULS = 30;
    private static final Map<ServerPlayer, Release> RELEASES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Formation> CORES = new IdentityHashMap<>();
    private static final Map<Entity, Shot> SHOTS = new IdentityHashMap<>();
    private static final Map<ServerPlayer, ResonancePaymentWindow> WINDOWS = new WeakHashMap<>();

    private record Release(ItemStack blade, ContractReference ref, long tick, BlackFoxSwordCoreGrowth.Profile profile, Formation expected) { }
    private record Shot(Formation formation, UUID target, long expires) { }
    static final class Formation {
        final ServerPlayer owner;
        final ContractReference ref;
        final long start;
        final ServerLevel level;
        final double power;
        BlackFoxSwordCoreGrowth.Profile profile;
        final BlackFoxCoreReactions reactions = new BlackFoxCoreReactions();
        final LinkedHashMap<UUID,BlackFoxSwordActorEntity> hunters = new LinkedHashMap<>();
        final Map<UUID,BlackFoxSwordActorEntity> emitters = new HashMap<>();
        boolean combo;
        long lastSwitch = -100, lastTick = Long.MIN_VALUE;
        long syncUntil = -1;
        final Set<Entity> shots = Collections.newSetFromMap(new IdentityHashMap<>());
        Vec3 centre;
        BlackFoxSwordCoreVisualEntity visual;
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

    /** Checked identity usable by pre-existing fox effects, including the offhand White Fox route. */
    public static ContractReference resident(ServerPlayer p, ItemStack blade) {
        if (!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()
                || !com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded()
                || !NativeBlackFoxEscrow.isHomeCarrier(blade)) return null;
        return com.maidweapon.port.fox.NativeFoxResidency.authorized(p,blade,BlackFoxVictoryCapture.ID);
    }

    public static boolean entitled(ServerPlayer owner, ItemStack blade) {
        if (resident(owner,blade)==null) return false;
        var art=BladeStateAccess.of(blade).orElse(null);
        return art!=null && !art.isSealed() && !art.isBroken() && ID.equals(art.getSlashArtsKey());
    }

    static void register(IEventBus bus) {
        bus.addListener(NativeBlackFoxSwordArt::registerArt);
        var events = NeoForge.EVENT_BUS;
        events.addListener(NativeBlackFoxSwordArt::playerTick);
        events.addListener((LivingEquipmentChangeEvent event) -> {
            if (event.getSlot() == EquipmentSlot.MAINHAND && event.getEntity() instanceof ServerPlayer player)
                refreshWeapon(player);
        });
        if ((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify"))) {
            events.addListener(NativeBlackSwordArtVerification::tick);
            events.addListener(NativeBlackSwordArtVerification::landed);
        }
        events.addListener(EventPriority.HIGHEST, NativeBlackFoxSwordArt::joined);
        events.addListener(EventPriority.HIGHEST, NativeBlackFoxSwordArt::impact);
        events.addListener(EventPriority.HIGHEST, BlackFoxSwordActorEntity::joined);
        events.addListener(EventPriority.HIGHEST, BlackFoxSwordActorEntity::incoming);
        events.addListener(EventPriority.HIGHEST, NativeBlackFoxSwordArt::protect);
        events.addListener(NativeBlackFoxSwordArt::landed);
        events.addListener(EventPriority.LOWEST, NativeBlackFoxSwordArt::death);
        events.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                clear(player);
                clearWeapon(player);
                WINDOWS.remove(player);
            }
        });
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) clear(player);
        });
        events.addListener((ServerStoppingEvent event) -> {
            for (var player : event.getServer().getPlayerList().getPlayers()) clearWeapon(player);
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
            for (var key : List.of(DEPLOY, SWITCH)) {
                event.register(ComboState.REGISTRY_KEY, key, () -> ComboState.Builder.newInstance()
                        .startAndEnd(0, 1).priority(-100)
                        .next(e -> NONE).nextOfTimeout(e -> NONE)
                        .clickAction(e -> { if (e instanceof ServerPlayer p) commit(p, key.equals(SWITCH)); }).build());
            }
        }
    }

    private static ResourceLocation choose(LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return NONE;
        RELEASES.remove(p);
        ItemStack blade = p.getMainHandItem();
        var ref = resident(p, blade);
        var state = BladeStateAccess.of(blade).orElse(null);
        var core = CORES.get(p);
        if (state == null || state.isBroken() || state.isSealed() || !ID.equals(state.getSlashArtsKey())
                || ref == null || !entitled(p,blade)) return NONE;
        var profile = BlackFoxSwordCoreGrowth.ready(ContractAbilityProgressionService.query(p, blade, ID));
        if (profile == null) return NONE;
        if (core != null) {
            if (!core.ref.equals(ref) || core.lastSwitch == p.level().getGameTime()) return NONE;
            if (!profile.has(BlackFoxSwordCoreGrowth.COMBO)) return deny(p,"combo_locked");
            if (!canSwitch(core, profile)) return deny(p,"follow_unavailable");
        }
        if (!p.getAbilities().instabuild && state.getProudSoulCount() < (core == null ? SOULS : SWITCH_SOULS))
            return deny(p,"souls");
        RELEASES.put(p, new Release(blade, ref, p.level().getGameTime(), profile, core));
        return core == null ? DEPLOY : SWITCH;
    }

    private static ResourceLocation deny(ServerPlayer player, String reason) {
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("maid_weapon.fox.sa."+reason),true);
        return NONE;
    }

    private static int cost(SpiritCosts.Action action) {
        return SpiritCosts.scaledPoints(NativeRules.resonance().maximum(), action.basisPoints);
    }

    private static boolean pay(ServerPlayer p, ItemStack blade, SpiritCosts.Action action) {
        if (resident(p,blade)==null) return false;
        var live=NativeChannelService.selectedLive(p.getServer(),p.getUUID(),blade);
        var attempt=NativeResonanceService.newAttempt();
        var result=live==null ? NativeResonanceService.payStored(p.getServer(),p.getUUID(),blade,cost(action),attempt)
                : NativeResonanceService.payLive(p.getServer(),p.getUUID(),live,cost(action),attempt);
        return result == Payment.PAID || result == Payment.WAIVED;
    }

    private static boolean canSwitch(Formation core, BlackFoxSwordCoreGrowth.Profile profile) {
        long age = core.level.getGameTime() - core.start;
        return profile.has(BlackFoxSwordCoreGrowth.COMBO) && core.owner.serverLevel() == core.level
                && age >= 0 && age < BlackFoxSwordCoreTimeline.DURATION
                && BlackFoxSwordCoreTimeline.canFollow((int)age, core.combo);
    }

    private static void commit(ServerPlayer p, boolean switching) {
        var release = RELEASES.remove(p);
        if (release == null || (release.expected != null) != switching || CORES.get(p) != release.expected
                || p.level().getGameTime() != release.tick
                || p.getMainHandItem() != release.blade || !p.isAlive() || p.isSpectator()
                || !release.ref.equals(resident(p, release.blade))
                || !entitled(p, release.blade)) return;
        var state = BladeStateAccess.of(release.blade).orElse(null);
        int souls = switching ? SWITCH_SOULS : SOULS;
        if (state == null || state.isBroken() || state.isSealed() || !ID.equals(state.getSlashArtsKey())
                || (!p.getAbilities().instabuild && state.getProudSoulCount() < souls)) return;
        if (switching && (!canSwitch(release.expected, release.profile)
                || release.expected.lastSwitch == release.tick)) return;
        if (!pay(p, release.blade, switching ? SpiritCosts.Action.BLACK_MODE : SpiritCosts.Action.BLACK_SUMMON)) {
            deny(p,"resonance");
            return;
        }
        if (!p.getAbilities().instabuild) state.setProudSoulCount(state.getProudSoulCount() - souls);
        if (!switching) {
            var formation = new Formation(p, release);
            CORES.put(p,formation);
            var visual = BlackFoxBossCompat.SWORD_CORE_VISUAL.get().create(formation.level);
            if (visual != null) {
                visual.born(formation.start);
                visual.setPos(formation.centre.add(0,7,0));
                if (formation.level.addFreshEntity(visual)) formation.visual = visual;
                else visual.discard();
            }
            return;
        }
        var core = release.expected;
        clearAttacks(core);
        core.profile = release.profile;
        core.combo = !core.combo;
        core.lastSwitch = release.tick;
        core.lastBarrage = (int)(release.tick - core.start);
        core.syncUntil = core.profile.has(BlackFoxSwordCoreGrowth.SYNC)
                ? release.tick + core.profile.count("sync_duration",24) : -1;
    }

    private static ItemStack original(Formation core) {
        var p = core.owner;
        if (!p.isAlive() || p.isSpectator() || p.serverLevel() != core.level) return ItemStack.EMPTY;
        for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            ItemStack item = p.getInventory().getItem(slot);
            if (!NativeBlackFoxEscrow.isHomeCarrier(item)) continue;
            var ref = resident(p, item);
            var state = BladeStateAccess.of(item).orElse(null);
            if (ref != null && ref.maid().equals(core.ref.maid()) && ref.binding().equals(core.ref.binding())
                    && entitled(p, item) && state != null && !state.isBroken() && !state.isSealed()
                    && ID.equals(state.getSlashArtsKey())) return item;
        }
        return ItemStack.EMPTY;
    }

    /** Actual owner's inventory blade, never the temporary native actor's copied equipment. */
    public record MasterySource(ServerPlayer owner, ItemStack blade) {}
    public static boolean formationSource(Entity entity) {
        return entity!=null && (SHOTS.containsKey(entity) || entity.getTags().contains(SHOT_TAG)
                || BlackFoxSwordActorEntity.actorOf(entity)!=null);
    }
    public static MasterySource masterySource(Entity entity) {
        if(entity==null) return null;
        var shot=SHOTS.get(entity);
        var actor=BlackFoxSwordActorEntity.actorOf(entity);
        var core=shot!=null ? shot.formation() : actor!=null ? actor.formation() : null;
        if(core==null || CORES.get(core.owner)!=core || entity.level()!=core.level || entity.isRemoved()) return null;
        var original=original(core);
        return original.isEmpty() ? null : new MasterySource(core.owner,original);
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
        if (event.getEntity() instanceof ServerPlayer p) {
            if (p.tickCount % 10 == 0) refreshWeapon(p);
            tick(p);
        }
    }

    static void refreshWeapon(ServerPlayer p) {
        double bonus = 0;
        var blade = p.getMainHandItem();
        if (p.isAlive() && !p.isSpectator() && NativeBlackFoxEscrow.isHomeCarrier(blade)) {
            var art = BladeStateAccess.of(blade).orElse(null);
            if (art != null && !art.isBroken() && !art.isSealed() && ID.equals(art.getSlashArtsKey())) {
                var profile = BlackFoxSwordCoreGrowth.ready(ContractAbilityProgressionService.query(p,blade,ID));
                if (profile != null) bonus = profile.number("weapon_attack_bonus",0);
            }
        }
        NativeFoxAttributes.apply(p,Attributes.ATTACK_DAMAGE,ATTACK,bonus);
    }

    private static void clearWeapon(ServerPlayer p) {
        NativeFoxAttributes.apply(p,Attributes.ATTACK_DAMAGE,ATTACK,0);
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
        if (core.lastTick == now) return;
        core.lastTick = now;
        if (age % 20 == 0) {
            // Forge refreshes running Cores when the owner levels, or a datapack changes the route.
            // Timers, cost receipts and projectile budgets are not restarted.
            var updated=BlackFoxSwordCoreGrowth.ready(ContractAbilityProgressionService.queryCarried(p,blade,ID));
            if(updated==null){clear(p);return;}
            if(core.combo&&!updated.has(BlackFoxSwordCoreGrowth.COMBO)){
                clearAttacks(core);core.combo=false;
            }
            if(!updated.has(BlackFoxSwordCoreGrowth.SYNC))core.syncUntil=-1;
            core.profile=updated;
        }
        core.reactions.tick(now, core.profile);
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
        core.emitters.values().removeIf(actor -> {
            if (actor.validVictim() && actor.shots() > 0) return false;
            actor.discard();
            return true;
        });
        var hub = core.centre.add(0, 7, 0);
        if (core.visual != null && !core.visual.isRemoved()) {
            core.visual.setPos(hub);
            core.visual.state(core.combo,now<core.syncUntil);
        } else if (age % 5 == 0) {
            core.level.sendParticles(ParticleTypes.WITCH,hub.x,hub.y,hub.z,4,.35,.2,.35,0);
        }
        if (age < BlackFoxSwordCoreTimeline.DEPLOY) return;
        boolean sync = now < core.syncUntil;
        if (core.combo || sync) hunt(core, blade);
        else clearHunters(core);
        int interval = core.profile.count("barrage_interval",12);
        if ((!core.combo || sync) && age - core.lastBarrage >= interval) {
            var targets = targets(core, blade, false, now);
            if (!targets.isEmpty()) {
                core.lastBarrage = (int) age;
                int budget = sync ? 1 : core.profile.count("projectile_count",4);
                for (int i = 0; i < budget && core.shots.size() < 46; i++) {
                    int cycle = (int)(age / interval) + i;
                    var target = i % 2 == 0 ? targets.getFirst() : targets.get(cycle % targets.size());
                    var from = hub.add(Math.cos(cycle * Math.PI / 3) * 2.4,0,Math.sin(cycle * Math.PI / 3) * 2.4);
                    int kind = cycle % 4;
                    if (kind == 3 && (!core.profile.has(BlackFoxSwordCoreGrowth.WAVE) || budget-i < 2)) kind = 0;
                    if (kind == 2 && !core.profile.has(BlackFoxSwordCoreGrowth.VERTICAL)) kind = 0;
                    if (kind == 1 && !core.profile.has(BlackFoxSwordCoreGrowth.DRIVE)) kind = 0;
                    if (kind == 0) fire(core, blade, target, from, true, now);
                    else emit(core, blade, target, from, kind);
                    if (kind == 3) i++; // The original WaveEdge fires two drives against one shared budget.
                }
            }
        }
        for (Vec3 origin; (origin = core.reactions.nextChain()) != null; ) {
            var candidates = targets(core, blade, core.combo, now);
            if (candidates.isEmpty()) continue;
            var from = origin.add(0, 1, 0);
            feedback(core, from, 8);
            for (int i = 0; i < core.profile.count("chain_count", 2); i++)
                fire(core, blade, candidates.get(i % candidates.size()), from, false, now);
        }
        if (age % 10 == 0 && core.profile.has(BlackFoxSwordCoreGrowth.MARK)) {
            for (var enemy : targets(core, blade, false, now))
                if (core.reactions.marked(enemy.getUUID(), now)) feedback(core, enemy.getEyePosition().add(0,.4,0), 1);
        }
    }

    private static void fire(Formation core, ItemStack blade, LivingEntity target, Vec3 from, boolean full, long now) {
        var owner = core.owner;
        if (core.shots.size() >= 46 || core.level.clip(new ClipContext(from, target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() != HitResult.Type.MISS) return;
        var kind = BuiltInRegistries.ENTITY_TYPE.getOptional(SWORD).orElse(null);
        if (kind == null || !(kind.create(core.level) instanceof EntityAbstractSummonedSword sword)) return;
        var aim = target.getEyePosition().subtract(from).normalize();
        sword.setOwner(owner);
        sword.setPos(from);
        sword.setColor(0xB04CE5);
        sword.setDamage(core.power * core.profile.number("core_damage_multiplier",1) * (full ? .35 : .2));
        sword.setPierce((byte)0);
        sword.shoot(aim.x, aim.y, aim.z, 1.25f, 0);
        sword.addTag(SHOT_TAG);
        core.shots.add(sword);
        SHOTS.put(sword, new Shot(core,target.getUUID(),now+38));
        // Shared formation payment window covers both barrage and all derived chain shots.
        if (!core.level.addFreshEntity(sword) || !fund(owner, blade)) remove(sword);
    }

    private static void emit(Formation core, ItemStack blade, LivingEntity target, Vec3 from, int kind) {
        int maximum = kind == 3 ? 44 : 45;
        if (core.shots.size() > maximum || !eligible(core,target,false)
                || core.level.clip(new ClipContext(from,target.getEyePosition(),ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,core.owner)).getType() != HitResult.Type.MISS) return;
        var actor = core.emitters.get(target.getUUID());
        if (actor == null || actor.isRemoved()) {
            if (core.emitters.size() >= core.profile.count("max_targets", 8)) return;
            actor = BlackFoxBossCompat.HUNTER.get().create(core.level);
            if (actor == null) return;
            actor.initialize(core,target,blade,core.owner.getAttributeValue(Attributes.ATTACK_DAMAGE),
                    () -> CORES.get(core.owner) == core && !original(core).isEmpty() && eligible(core,target,false));
            actor.setPos(from);
            if (!core.level.addFreshEntity(actor)) {
                actor.discard();
                return;
            }
            core.emitters.put(target.getUUID(),actor);
        }
        if (fund(core.owner,blade)) actor.emit(from,kind,core.power * core.profile.number("core_damage_multiplier",1) * .6);
    }

    static boolean captureDrive(BlackFoxSwordActorEntity actor, EntityDrive drive) {
        var core = actor.formation();
        if (core == null || CORES.get(core.owner) != core || core.shots.size() >= 46) return false;
        drive.addTag(SHOT_TAG);
        core.shots.add(drive);
        SHOTS.put(drive,new Shot(core,actor.victim().getUUID(),core.level.getGameTime()+60));
        return true;
    }

    private static void feedback(Formation core, Vec3 at, int count) {
        core.level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, count, .2, .2, .2, 0);
    }

    private static void landed(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        var target = event.getEntity();
        var direct = event.getSource().getDirectEntity();
        var traced = NativeBlackCombatScope.currentProjectile();
        var shot = SHOTS.get(traced != null ? traced : direct);
        if (shot == null) shot = SHOTS.get(direct);
        var core = shot != null && shot.target.equals(target.getUUID()) ? shot.formation : null;
        if (core == null) {
            var actor = BlackFoxSwordActorEntity.actorOf(traced);
            if (actor == null) actor = BlackFoxSwordActorEntity.actorOf(direct);
            if (actor != null && actor.victim() == target) core = actor.formation();
        }
        if (core != null && CORES.get(core.owner) == core && !original(core).isEmpty() && eligible(core,target,false))
            core.reactions.mark(target.getUUID(), core.level.getGameTime(), core.profile);

        if (!(target instanceof ServerPlayer hurt) || !(event.getSource().getEntity() instanceof LivingEntity enemy)) return;
        var defending = CORES.get(hurt);
        if (defending == null || !defending.profile.has(BlackFoxSwordCoreGrowth.RETALIATE)
                || !eligible(defending,enemy,defending.combo) || original(defending).isEmpty()) return;
        long now = defending.level.getGameTime();
        if (defending.reactions.hitOwner(enemy.getUUID(), now, defending.profile)) {
            if (!defending.combo) defending.lastBarrage = Math.min(defending.lastBarrage,
                    (int)(now - defending.start) - defending.profile.count("barrage_interval",12));
            feedback(defending, enemy.position().add(0,1,0), 8);
        }
    }

    private static void death(LivingDeathEvent event) {
        var target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) return;
        if (target instanceof ServerPlayer player) {
            clear(player);
            clearWeapon(player);
            WINDOWS.remove(player);
            return;
        }
        for (var core : CORES.values()) {
            if (core.level != level) continue;
            double radius = core.profile.barrageRadius();
            core.reactions.death(target.getUUID(), target.position(), level.getGameTime(), core.profile,
                    target.position().distanceToSqr(core.centre) <= radius * radius);
        }
    }

    private static boolean fund(ServerPlayer owner, ItemStack blade) {
        return WINDOWS.computeIfAbsent(owner, ignored -> new ResonancePaymentWindow())
                .pay(owner.getServer().overworld().getGameTime(),20,
                        () -> pay(owner,blade,SpiritCosts.Action.BLACK_UPKEEP));
    }

    private static boolean canHunt(Formation core, LivingEntity target) {
        return CORES.get(core.owner) == core && (core.combo || core.level.getGameTime() < core.syncUntil)
                && !original(core).isEmpty() && eligible(core, target, true);
    }

    private static boolean eligible(Formation core, LivingEntity target, boolean melee) {
        double radius = melee ? core.profile.comboRadius() : core.profile.barrageRadius();
        return target.level() == core.level && hostile(core.owner, target)
                && target.position().distanceToSqr(core.centre) <= radius * radius
                && core.level.clip(new ClipContext(core.centre.add(0,7,0), target.getEyePosition(),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, core.owner)).getType() == HitResult.Type.MISS;
    }

    private static void hunt(Formation core, ItemStack blade) {
        core.hunters.values().removeIf(hunter -> {
            if (hunter.validVictim()) return false;
            hunter.discard();
            return true;
        });
        long now = core.level.getGameTime();
        var lock = lock(core, blade);
        var targets = targets(core, blade, true, now);
        if (targets.isEmpty() || !fund(core.owner, blade)) {
            clearHunters(core);
            return;
        }
        for (var target : targets) {
            if (core.hunters.containsKey(target.getUUID())) continue;
            if (core.hunters.size() >= core.profile.hunters()) {
                // A confirmed native lock or fresh attacker can redirect a busy actor. Ordinary reordering cannot.
                int priority = priority(core, target, lock, now);
                if (priority < 3) continue;
                var lowest = core.hunters.values().stream()
                        .min(Comparator.comparingInt(actor -> priority(core, actor.victim(), lock, now))).orElseThrow();
                if (priority <= priority(core, lowest.victim(), lock, now)) continue;
                core.hunters.remove(lowest.victim().getUUID());
                lowest.discard();
            }
            var actor = BlackFoxBossCompat.HUNTER.get().create(core.level);
            if (actor == null) break;
            actor.initialize(core,target,blade,core.owner.getAttributeValue(Attributes.ATTACK_DAMAGE),
                    () -> canHunt(core,target));
            if (core.level.addFreshEntity(actor)) core.hunters.put(target.getUUID(),actor);
            else actor.discard();
        }
        core.hunters.values().forEach(BlackFoxSwordActorEntity::attack);
    }

    private static Entity lock(Formation core, ItemStack blade) {
        return core.profile.has(BlackFoxSwordCoreGrowth.FOCUS)
                ? BladeStateAccess.of(blade).map(state -> core.level.getEntity(state.getTargetEntityId())).orElse(null)
                : null;
    }

    private static int priority(Formation core, LivingEntity target, Entity lock, long now) {
        return BlackFoxSwordCoreTargeting.priority(core.profile,
                core.reactions.retaliating(target.getUUID(), now), target == lock,
                core.owner.distanceToSqr(target) <= 16 || target instanceof Mob mob && mob.getTarget() == core.owner,
                core.reactions.marked(target.getUUID(), now));
    }

    private static List<LivingEntity> targets(Formation core, ItemStack blade, boolean melee, long now) {
        double radius = melee ? core.profile.comboRadius() : core.profile.barrageRadius();
        var bounds = new AABB(core.centre, core.centre).inflate(radius);
        var lock = lock(core, blade);
        return core.level.getEntitiesOfClass(LivingEntity.class, bounds, target -> eligible(core, target, melee)).stream()
                .sorted(Comparator.<LivingEntity>comparingInt(t -> priority(core,t,lock,now)).reversed()
                        .thenComparingDouble(t -> t.position().distanceToSqr(core.centre)).thenComparing(Entity::getUUID))
                .limit(core.profile.count("max_targets", 8)).toList();
    }

    static List<BlackFoxSwordActorEntity> hunters(ServerPlayer p) {
        var core = CORES.get(p);
        return core == null ? List.of() : List.copyOf(core.hunters.values());
    }

    private static void clearHunters(Formation core) {
        core.hunters.values().forEach(Entity::discard);
        core.hunters.clear();
    }

    private static void clearAttacks(Formation core) {
        clearHunters(core);
        core.emitters.values().forEach(Entity::discard);
        core.emitters.clear();
        for (var sword : List.copyOf(core.shots)) remove(sword);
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
        if (shot != null && !(event.getProjectile() instanceof EntityDrive) && event.getRayTraceResult() instanceof EntityHitResult hit && !accepts(shot, hit.getEntity())) {
            event.setCanceled(true);
            remove(event.getProjectile());
        }
    }

    private static void protect(LivingIncomingDamageEvent event) {
        var traced = NativeBlackCombatScope.currentProjectile();
        var source = traced != null && traced.getTags().contains(SHOT_TAG) ? traced : event.getSource().getDirectEntity();
        if (source != null && source.getTags().contains(SHOT_TAG)) {
            var shot = SHOTS.get(source);
            if (shot == null || !accepts(shot,event.getEntity())) event.setCanceled(true);
        }
    }

    static List<Entity> liveShots(ServerPlayer p) {
        var core = CORES.get(p);
        return core == null ? List.of() : core.shots.stream().filter(e -> !e.isRemoved()).toList();
    }

    static int shots(ServerPlayer p) { var core = CORES.get(p); return core == null ? 0 : core.shots.size(); }
    static boolean active(ServerPlayer p) { return CORES.containsKey(p); }
    static boolean activeFeature(ServerPlayer p, ResourceLocation feature) {
        var core=CORES.get(p);return core!=null && core.profile.has(feature);
    }
    static void clear(ServerPlayer p) {
        RELEASES.remove(p);
        var core = CORES.remove(p);
        if (core != null) {
            clearAttacks(core);
            if (core.visual != null) core.visual.discard();
        }
    }

    private static void remove(Entity entity) {
        var shot = SHOTS.remove(entity);
        if (shot != null) shot.formation.shots.remove(entity);
        entity.discard();
    }

    private NativeBlackFoxSwordArt() { }
}
