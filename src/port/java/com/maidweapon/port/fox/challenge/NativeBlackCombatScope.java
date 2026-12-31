package com.maidweapon.port.fox.challenge;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Explicit identity scope for native Boss attacks. Never uses a name, skin, or held item as identity. */
public final class NativeBlackCombatScope implements AutoCloseable {
    private static final Map<Mob,NativeBlackCombatScope> ACTORS=new IdentityHashMap<>();
    private static final Map<Entity,NativeBlackCombatScope> SHOTS=new IdentityHashMap<>();
    private static final String SHOT_TAG="maid_weapon_black_fox_native_attack";
    private final Mob actor;
    private final ServerPlayer challenger;
    private final net.minecraft.core.BlockPos arena;
    private final Set<Entity> projectiles=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Entity> ranged=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Entity> pending=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final ThreadLocal<Entity> ACTIVE_PROJECTILE=new ThreadLocal<>();
    private java.util.function.Predicate<Entity> rangedGuard=source->false;
    private java.util.function.Predicate<Entity> held=source->false;
    private boolean nativeCombo,closed;
    private java.util.function.Predicate<Entity> guard=source->false;
    private NativeBlackCombatScope(Mob actor,ServerPlayer challenger,net.minecraft.core.BlockPos arena){
        this.actor=actor;this.challenger=challenger;this.arena=arena.immutable();
    }
    static NativeBlackCombatScope open(Mob actor,ServerPlayer challenger,net.minecraft.core.BlockPos arena){
        if(actor.getServer()==null||!actor.getServer().isSameThread()||actor.level()!=challenger.level()
            ||!actor.level().dimension().location().toString().equals("maid_weapon:fox_challenge")
            ||ACTORS.containsKey(actor)||!FoxChallengeArena.contains(arena,actor.getX(),actor.getY(),actor.getZ()))
            throw new IllegalStateException("Invalid black fox combat scope");
        var scope=new NativeBlackCombatScope(actor,challenger,arena);ACTORS.put(actor,scope);return scope;
    }
    static NativeBlackCombatScope forActor(Mob actor){return ACTORS.get(actor);}
    static NativeBlackCombatScope forSource(Entity source){return source==null?null:of(source);}
    public static Entity currentProjectile(){return ACTIVE_PROJECTILE.get();}
    public static AutoCloseable traceProjectile(Entity source){
        Entity previous=ACTIVE_PROJECTILE.get();ACTIVE_PROJECTILE.set(source);
        return ()->{if(previous==null)ACTIVE_PROJECTILE.remove();else ACTIVE_PROJECTILE.set(previous);};
    }
    void rangedPolicy(java.util.function.Predicate<Entity> guard,java.util.function.Predicate<Entity> held){this.rangedGuard=guard;this.held=held;}
    boolean publish(Projectile projectile){
        prune();
        if(!valid()||projectile.getOwner()!=actor||ranged.size()>=128)return false;
        pending.add(projectile);
        try{return actor.level().addFreshEntity(projectile)&&ranged.contains(projectile);}
        finally{pending.remove(projectile);}
    }
    boolean ownsRanged(Entity source){return ranged.contains(source);}
    boolean held(Entity source){return held.test(source);}
    boolean rangedParry(Entity source){return rangedGuard.test(source);}
    Mob actor(){return actor;}
    ServerPlayer challenger(){return challenger;}
    boolean valid(){
        return !closed&&ACTORS.get(actor)==this&&actor.isAlive()&&!actor.isRemoved()&&challenger.isAlive()
            &&!challenger.isRemoved()&&!challenger.isSpectator()&&!challenger.isCreative()&&actor.level()==challenger.level()
            &&FoxChallengeArena.contains(arena,challenger.getX(),challenger.getY(),challenger.getZ());
    }
    private boolean validTarget(Entity target) {
        return actor instanceof BlackFoxCombatant boss && target instanceof ServerPlayer player
                ? BlackFoxEncounters.member(boss,player) : target==challenger;
    }
    void beginCombo(java.util.function.Predicate<Entity> guard){if(!valid())throw new IllegalStateException("Inactive encounter");this.guard=Objects.requireNonNull(guard);nativeCombo=true;}
    boolean combo(){return valid()&&nativeCombo;}
    void endCombo(){
        nativeCombo=false;guard=source->false;
        for(var shot:projectiles){SHOTS.remove(shot,this);shot.discard();}
        projectiles.clear();
    }
    int shots(){return projectiles.size();}
    void prune(){projectiles.removeIf(e->{if(e.isRemoved()){SHOTS.remove(e,this);return true;}return false;});ranged.removeIf(e->{if(e.isRemoved()){SHOTS.remove(e,this);return true;}return false;});}
    public static boolean actor(Entity entity){return ACTORS.containsKey(entity)||entity instanceof BlackFoxSwordActorEntity;}
    private static NativeBlackCombatScope of(Entity source){
        var shot=SHOTS.get(source);if(shot!=null)return shot;
        if(source instanceof Projectile p)return ACTORS.get(p.getOwner());
        return ACTORS.get(source);
    }
    /** null means unrelated: leave the original selector untouched. Empty means deny. */
    public static List<Entity> targets(Entity source,AABB bounds,double reach){
        Entity attacker=source;
        Entity traced=ACTIVE_PROJECTILE.get();
        if(traced instanceof Projectile p&&p.getOwner()==source)source=traced;
        var scope=of(source);
        if(scope==null)return source.getTags().contains(SHOT_TAG)?List.of():BlackFoxSwordActorEntity.targets(source,bounds,reach);
        boolean ranged=scope.ranged.contains(source);
        if(!scope.valid()||source.isRemoved()||(!ranged&&(!scope.combo()||source!=scope.actor&&!scope.projectiles.contains(source)))||ranged&&scope.held(source))return List.of();
        var result = new ArrayList<Entity>();
        var candidates = scope.actor instanceof BlackFoxCombatant boss
                ? BlackFoxEncounters.members(boss) : List.of(scope.challenger);
        for (var target : candidates) {
            if (!scope.validTarget(target) || !bounds.intersects(target.getBoundingBox())
                    || reach > 0 && attacker.distanceToSqr(target) > reach * reach) continue;
            if (target == scope.challenger && (ranged ? scope.rangedGuard : scope.guard).test(source)) continue;
            result.add(target);
        }
        return List.copyOf(result);
    }
    public static void joined(EntityJoinLevelEvent e){
        if(e.getLevel().isClientSide())return;
        if(!(e.getEntity() instanceof Projectile shot))return;
        var scope=ACTORS.get(shot.getOwner());
        if(scope==null){if(shot.getTags().contains(SHOT_TAG))e.setCanceled(true);return;}
        if(scope.pending.contains(shot)&&scope.valid()){shot.addTag(SHOT_TAG);scope.ranged.add(shot);SHOTS.put(shot,scope);return;}
        if(!scope.combo()||scope.projectiles.size()>=128){e.setCanceled(true);return;}
        // Only registered native slash projectiles from the live B callback are admitted.
        if(!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).getNamespace().equals("slashblade")){
            e.setCanceled(true);return;
        }
        shot.addTag(SHOT_TAG);scope.projectiles.add(shot);SHOTS.put(shot,scope);
    }
    public static void incoming(LivingIncomingDamageEvent e){
        var source=e.getSource();var direct=source.getDirectEntity();var owner=source.getEntity();
        var scope=direct==null?null:of(direct);if(scope==null&&owner!=null)scope=of(owner);
        Entity traced=ACTIVE_PROJECTILE.get();
        if(scope!=null){
            Entity shot=traced instanceof Projectile p&&p.getOwner()==scope.actor?traced:direct;
            if(!scope.valid()||!scope.validTarget(e.getEntity())||shot instanceof Projectile&&!scope.projectiles.contains(shot)&&!scope.ranged.contains(shot))e.setCanceled(true);
        }
        else if(scope==null&&(direct!=null&&direct.getTags().contains(SHOT_TAG)||traced!=null&&traced.getTags().contains(SHOT_TAG)))e.setCanceled(true);
    }
    @Override public void close(){
        if(closed)return;endCombo();for(var shot:ranged){SHOTS.remove(shot,this);shot.discard();}ranged.clear();pending.clear();closed=true;ACTORS.remove(actor,this);
    }
    public static void stopped(ServerStoppedEvent e){
        for(var scope:List.copyOf(ACTORS.values()))scope.close();SHOTS.clear();
    }
}
