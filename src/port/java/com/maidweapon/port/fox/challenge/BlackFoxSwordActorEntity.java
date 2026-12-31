package com.maidweapon.port.fox.challenge;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.entity.EntityDrive;
import mods.flammpfeil.slashblade.slasharts.Drive;
import mods.flammpfeil.slashblade.slasharts.WaveEdge;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Port of the invisible Forge Sword Core hunter. Native callbacks never run on the real player. */
final class BlackFoxSwordActorEntity extends PathfinderMob {
    private record Launch(BlackFoxSwordActorEntity actor, Vec3 from) { }
    private static final ThreadLocal<Launch> LAUNCH = new ThreadLocal<>();
    private static final String SHOT_TAG = "maid_weapon.sword_core_combo";
    private final Set<Projectile> shots = Collections.newSetFromMap(new IdentityHashMap<>());
    private LivingEntity victim;
    private NativeBlackFoxSwordArt.Formation formation;
    private BooleanSupplier eligible = () -> false;
    private NativeBlackCombo driver;
    private boolean executing, emitting;
    private int rest;

    BlackFoxSwordActorEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setInvisible(true);
        setInvulnerable(true);
        setNoGravity(true);
        noPhysics = true;
    }

    void initialize(NativeBlackFoxSwordArt.Formation formation, LivingEntity target, ItemStack blade, double power, BooleanSupplier eligible) {
        this.formation = formation;
        this.victim = target;
        this.eligible = eligible;
        var proxy = blade.copy();
        // Never let an actor copy carry the original contract, receipt, or a callable custom SA.
        var components = com.maidweapon.port.init.PortDataTypes.CONTRACT_CHANNELS;
        proxy.remove(components.get());
        proxy.remove(com.maidweapon.port.init.PortDataTypes.BLACK_FOX_HOME.get());
        proxy.remove(com.maidweapon.port.init.PortDataTypes.CONTRACT_REFERENCE.get());
        var state = BladeStateAccess.of(proxy).orElseThrow();
        state.setSlashArtsKey(ResourceLocation.parse("slashblade:none"));
        proxy.set(net.minecraft.core.component.DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(false));
        setItemSlot(EquipmentSlot.MAINHAND, proxy);
        getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(power);
        moveTo(target.position());
        driver = new NativeBlackCombo(this,proxy,()->victim,this::validVictim,
                ()->shots.removeIf(Entity::isRemoved),this::clearShots);
    }

    boolean validVictim() {
        return !isRemoved() && victim != null && victim.isAlive() && victim.level() == level() && eligible.getAsBoolean();
    }

    void attack() {
        if (!validVictim()) { discard(); return; }
        var offset = new Vec3(Math.cos(getId()*1.7),0,Math.sin(getId()*1.7)).scale(2);
        setPos(victim.position().add(offset));
        setDeltaMovement(Vec3.ZERO);
        var aim = victim.getEyePosition().subtract(getEyePosition());
        setYRot((float)(Math.toDegrees(Math.atan2(aim.z,aim.x))-90));
        setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
        yBodyRot = getYRot();
        yHeadRot = getYRot();
        if (rest > 0) { rest--; return; }
        executing = true;
        try {
            if (driver.stage() == null) driver.start(()->{});
            driver.tick();
            if (driver.finished()) { driver.stop(); rest = 4; }
        } finally { executing = false; }
    }

    /** Invoke the native arts with the Forge rotations, speeds and wave budget. */
    void emit(Vec3 from, int kind, double damage) {
        if (!validVictim()) return;
        setPos(from.add(0,-getEyeHeight()*.75,0));
        var aim = victim.getEyePosition().subtract(from);
        setYRot((float)(Math.toDegrees(Math.atan2(aim.z,aim.x))-90));
        setXRot((float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance())));
        yRotO = getYRot();
        xRotO = getXRot();
        yBodyRot = getYRot();
        yHeadRot = getYRot();
        shots.removeIf(Entity::isRemoved);
        emitting = true;
        var previous = LAUNCH.get();
        LAUNCH.set(new Launch(this,from));
        try {
            if (kind == 3) WaveEdge.doSlash(this,90f,60,0xB04CE5,Vec3.ZERO,false,damage/2,
                    mods.flammpfeil.slashblade.util.KnockBacks.cancel,1.25f,1.6f,1);
            else Drive.doSlash(this,kind == 2 ? -90f : 0f,60,0xB04CE5,Vec3.ZERO,false,damage,
                    mods.flammpfeil.slashblade.util.KnockBacks.cancel,1.5f);
        } finally {
            emitting = false;
            if (previous == null) LAUNCH.remove(); else LAUNCH.set(previous);
        }
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && !validVictim()) discard();
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public void remove(RemovalReason reason) {
        if (driver != null) driver.stop();
        super.remove(reason);
    }

    private void clearShots() {
        shots.forEach(Entity::discard);
        shots.clear();
    }

    LivingEntity victim() { return victim; }
    NativeBlackFoxSwordArt.Formation formation() { return formation; }
    int shots() { return shots.size(); }
    ResourceLocation stage() { return driver == null ? null : driver.stage(); }

    private boolean allows(Entity source) {
        return validVictim() && (source == this ? executing : shots.contains(source) && !source.isRemoved());
    }

    static BlackFoxSwordActorEntity actorOf(Entity source) {
        if (source instanceof Projectile projectile) source = projectile.getOwner();
        return source instanceof BlackFoxSwordActorEntity actor ? actor : null;
    }

    /** Null means this is not a Sword Core attack. An inactive Sword Core always fails closed. */
    static List<Entity> targets(Entity source, AABB bounds, double reach) {
        var actor = actorOf(source);
        if (actor == null) return source.getTags().contains(SHOT_TAG) ? List.of() : null;
        var traced = NativeBlackCombatScope.currentProjectile();
        if (actorOf(traced) == actor) source = traced;
        if (!actor.allows(source) || !bounds.intersects(actor.victim.getBoundingBox())
                || reach > 0 && source.distanceToSqr(actor.victim) > reach*reach) return List.of();
        return List.of(actor.victim);
    }

    static void joined(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Projectile shot)) return;
        var actor = actorOf(shot);
        // In this SlashBlade version WaveEdge adds each drive before setting owner or position.
        var launch = LAUNCH.get();
        if (actor == null && shot instanceof EntityDrive && shot.getOwner() == null && launch != null) {
            actor = launch.actor();
            shot.setOwner(actor);
            shot.setPos(launch.from());
        }
        if (actor == null) {
            if (shot.getTags().contains(SHOT_TAG)) event.setCanceled(true);
            return;
        }
        if ((!actor.executing && !actor.emitting) || !actor.validVictim() || actor.shots.size() >= 24
                || !BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).getNamespace().equals("slashblade")) {
            event.setCanceled(true);
            return;
        }
        if (actor.emitting) {
            if (!(shot instanceof EntityDrive drive) || !NativeBlackFoxSwordArt.captureDrive(actor, drive)) {
                event.setCanceled(true);
                return;
            }
            drive.setColor(0xB04CE5);
        }
        shot.addTag(SHOT_TAG);
        actor.shots.add(shot);
        if (shot instanceof mods.flammpfeil.slashblade.entity.EntitySlashEffect slash) slash.setColor(0xB04CE5);
    }

    static void incoming(LivingIncomingDamageEvent event) {
        var direct = event.getSource().getDirectEntity();
        var traced = NativeBlackCombatScope.currentProjectile();
        var actor = actorOf(direct);
        if (actor == null) actor = actorOf(event.getSource().getEntity());
        if (actor == null) actor = actorOf(traced);
        if (actor != null) {
            var source = actorOf(traced) == actor ? traced : direct;
            if (source == null || !actor.allows(source) || event.getEntity() != actor.victim) event.setCanceled(true);
        } else if ((direct != null && direct.getTags().contains(SHOT_TAG)) || (traced != null && traced.getTags().contains(SHOT_TAG))) {
            event.setCanceled(true);
        }
    }
}
