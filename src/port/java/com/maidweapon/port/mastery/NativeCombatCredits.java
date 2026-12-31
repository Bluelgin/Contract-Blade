package com.maidweapon.port.mastery;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.domain.mastery.MonsterTierRegistry;
import com.maidweapon.port.compat.NativeSlashBladeProjection;
import com.maidweapon.port.fox.challenge.NativeBlackFoxSwordArt;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Server evidence only. Neither the target nor an item can nominate a player or grant a level. */
public final class NativeCombatCredits {
    /** A real selected inventory stack; live identifies the resonance pool, not who swung the weapon. */
    public record Attack(ServerPlayer owner, ItemStack carrier, ContractReference ref, EntityMaid live) {}
    private enum Purpose { MASTERY, EMBLEM, NATIVE_BLADE }
    private record Launch(Attack attack, Entity shooter, boolean mastery, boolean emblem, boolean nativeBlade) {}
    private static final Map<Projectile,Launch> LAUNCHES=new WeakHashMap<>();
    private static final Set<Projectile> OBSERVED_NATIVE_BIRTHS=Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<LivingEntity,Attack> HITS=new WeakHashMap<>();
    private static final Set<LivingEntity> SETTLED=Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<ServerPlayer,Map<UUID,Long>> COMBAT=new WeakHashMap<>();

    private static boolean available(ServerPlayer p) {
        return p!=null && p.getServer()!=null && p.getServer().isSameThread() && p.isAlive() && !p.isRemoved() && !p.isSpectator();
    }

    /** Cheap component/hub filter first. A soul slab, display copy or arbitrary item isn't a combat weapon. */
    private static Attack authorized(ServerPlayer p, ItemStack stack) {
        if (!available(p) || stack==null || stack.isEmpty()) return null;
        var hint=NativeChannelService.displayReference(stack);
        if (hint==null || !p.getUUID().equals(hint.owner()) || !NativeCarriers.formalWeapon(stack)) return null;
        var server=p.getServer();
        var stored=NativeChannelService.selected(server,p.getUUID(),stack);
        if (stored!=null) return new Attack(p,stack,stored,null);
        var live=NativeChannelService.selectedLive(server,p.getUUID(),stack);
        return live==null ? null : new Attack(p,stack,hint,live);
    }

    private static boolean carried(ServerPlayer owner,ItemStack carrier) {
        for(int i=0;i<owner.getInventory().getContainerSize();i++)
            if(owner.getInventory().getItem(i)==carrier) return true;
        return false;
    }

    private static Attack maidAttack(EntityMaid maid) {
        if (maid.getServer()==null || maid.getOwnerUUID()==null || !maid.isAlive() || maid.isRemoved()) return null;
        // The loaded level also indexes integrated/fake server-player actors; TLM's helper can
        // be PlayerList-only. Both paths are authoritative server lookups of the recorded owner.
        var p=maid.level().getPlayerByUUID(maid.getOwnerUUID()) instanceof ServerPlayer local ? local
            : maid.getServer().getPlayerList().getPlayer(maid.getOwnerUUID());
        if (!available(p) || !maid.getOwnerUUID().equals(p.getUUID())) return null;
        Attack found=null;
        for(int i=0;i<p.getInventory().getContainerSize();i++) {
            ItemStack stack=p.getInventory().getItem(i);
            var hint=NativeChannelService.displayReference(stack);
            if(hint==null || !maid.getUUID().equals(hint.maid())) continue;
            var candidate=authorized(p,stack);
            if(candidate==null || candidate.live()!=maid) continue;
            if(found!=null) return null; // Ambiguous physical carrier, not an extra source of credit.
            found=candidate;
        }
        return found;
    }

    /** Only load the actual optional native proxy classes when SlashBlade is installed. */
    private static final class BladeOrigins {
        static Entity trace() { return com.maidweapon.port.fox.challenge.NativeBlackCombatScope.currentProjectile(); }
        static Attack origin(Entity entity) {
            var source=NativeBlackFoxSwordArt.masterySource(entity);
            return source==null ? null : authorized(source.owner(),source.blade());
        }
        static boolean formation(Entity entity) { return NativeBlackFoxSwordArt.formationSource(entity); }
    }

    private static Attack actor(Entity entity) {
        if (entity instanceof ServerPlayer p) return authorized(p,p.getMainHandItem());
        if (entity instanceof EntityMaid maid) return maidAttack(maid);
        return entity!=null && NativeSlashBladeSupport.loaded() ? BladeOrigins.origin(entity) : null;
    }

    /** Two independent trusted classifiers can recognize the same launch, never a different weapon or shooter. */
    private static void remember(Projectile shot, Launch next) {
        LAUNCHES.merge(shot,next,(old,add)->{
            var a=old.attack(); var b=add.attack();
            if(old.shooter()!=add.shooter() || a.owner()!=b.owner() || a.carrier()!=b.carrier()
                    || !a.ref().equals(b.ref())) return old;
            return new Launch(a,old.shooter(),old.mastery()||add.mastery(),old.emblem()||add.emblem(),old.nativeBlade()||add.nativeBlade());
        });
    }

    /** A trusted addon can qualify its own skill at actual birth; never claim a kill from impact-time NBT. */
    public static void stampLaunch(Projectile shot, ServerPlayer owner, ItemStack original) {
        if (shot==null || shot.level().isClientSide || !available(owner) || shot.level()!=owner.level()
                || shot.getOwner()!=owner || !carried(owner,original)) return;
        var a=authorized(owner,original);
        if (a!=null) remember(shot,new Launch(a,owner,true,false,false));
    }

    public static void joined(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide() || event.loadedFromDisk() || event.isCanceled()
                || !(event.getEntity() instanceof Projectile shot)) return;
        boolean slash=BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).getNamespace().equals("slashblade")
            && NativeSlashBladeSupport.loaded();
        // Remember even unqualified births: a later join cannot attach new SE provenance.
        boolean nativeBirth=slash && OBSERVED_NATIVE_BIRTHS.add(shot);
        Entity shooter=shot.getOwner();
        if(shooter==null) return;
        // Ignore unrelated projectiles before consulting contract state. Only the identified native shooter is evidence.
        boolean formation=slash && BladeOrigins.formation(shot);
        boolean ordinary=shooter instanceof ServerPlayer p && !formation
            && NativeEmblemCombat.ordinaryProjectile(shot,p.getMainHandItem());
        if(!slash && !ordinary) return;
        var a=formation ? BladeOrigins.origin(shot) : actor(shooter);
        if(a==null || a.owner().level()!=shot.level()) return;
        boolean mastery=slash && NativeSlashBladeSupport.isBlade(a.carrier());
        if(!mastery && !ordinary) return;
        // A duplicate event cannot substitute the carrier after launch.
        boolean nativeBlade=nativeBirth && mastery && (shooter instanceof ServerPlayer
                || shooter instanceof EntityMaid maid && NativeSlashBladeProjection.matches(a.owner(),maid,a.carrier()));
        remember(shot,new Launch(a,shooter,mastery,ordinary,nativeBlade));
    }

    /** A scoped native area tick rewrites DamageSource to its owner. Never mistake it for fresh melee. */
    private static Attack resolve(DamageSource source, Purpose purpose) {
        if(source==null) return null;
        var scoped=NativeSlashBladeSupport.loaded() ? BladeOrigins.trace() : null;
        var direct=source.getDirectEntity();
        var origin=scoped==null ? direct : scoped;
        if(origin instanceof Projectile shot) {
            var launch=LAUNCHES.get(shot);
            if(launch==null || !(switch(purpose) {
                    case MASTERY -> launch.mastery();
                    case EMBLEM -> launch.emblem();
                    case NATIVE_BLADE -> launch.nativeBlade();
                }) || shot.getOwner()!=launch.shooter() || source.getEntity()!=launch.shooter()
                || scoped!=null && direct!=shot && direct!=launch.shooter()) return null;
            var saved=launch.attack();
            if(!available(saved.owner()) || saved.owner().level()!=shot.level() || !carried(saved.owner(),saved.carrier())) return null;
            var current=authorized(saved.owner(),saved.carrier());
            return current!=null && current.ref().equals(saved.ref()) ? current : null;
        }
        if(scoped!=null || direct==null || direct!=source.getEntity()) return null;
        if(direct instanceof ServerPlayer && !source.is(DamageTypes.PLAYER_ATTACK)) return null;
        if (purpose==Purpose.NATIVE_BLADE) {
            if (!(direct instanceof ServerPlayer) && !(direct instanceof EntityMaid && source.is(DamageTypes.MOB_ATTACK)))
                return null;
            var a=actor(direct);
            if(a==null || !NativeSlashBladeSupport.isBlade(a.carrier())) return null;
            if(direct instanceof EntityMaid maid && !NativeSlashBladeProjection.matches(a.owner(),maid,a.carrier())) return null;
            return a;
        }
        return purpose!=Purpose.EMBLEM || direct instanceof ServerPlayer ? actor(direct) : null;
    }

    public static Attack resolveHit(DamageSource source) { return resolve(source,Purpose.MASTERY); }
    public static Attack forEmblem(DamageSource source) { return resolve(source,Purpose.EMBLEM); }
    /** Original blade for a native attack, not merely evidence that its owner earns mastery. */
    public static Attack resolveNativeBladeHit(DamageSource source) { return resolve(source,Purpose.NATIVE_BLADE); }

    private static void report(Attack attack) {
        if(attack==null) return;
        long now=attack.owner().getServer().overworld().getGameTime();
        var map=COMBAT.computeIfAbsent(attack.owner(),p->new HashMap<>());
        map.values().removeIf(t->t<=now);
        if(map.size()<512||map.containsKey(attack.ref().maid()))
            map.put(attack.ref().maid(),now+com.maidweapon.port.config.NativeRules.combatTimeout());
    }
    public static boolean fighting(ServerPlayer p,UUID maid,long now) {
        var map=COMBAT.get(p);
        return map!=null && map.getOrDefault(maid,0L)>now;
    }

    public static void damaged(LivingDamageEvent.Post event) {
        var target=event.getEntity();
        if(target.level().isClientSide || !(event.getNewDamage()>0) || !Float.isFinite(event.getNewDamage())) return;
        var hit=resolveHit(event.getSource());
        report(hit);
        com.maidweapon.port.resonance.NativeBondRecovery.damage(event.getSource().getEntity(),target,hit);
        if(hit!=null && !SETTLED.contains(target)) HITS.put(target,hit);
        else HITS.remove(target); // A later ordinary/foreign strike replaces prior proof.
    }

    public static void death(LivingDeathEvent event) {
        var target=event.getEntity();
        if(target.level().isClientSide || event.isCanceled()) return;
        if(target instanceof ServerPlayer p) { com.maidweapon.port.resonance.NativeBondRecovery.death(p); forget(p); HITS.remove(p); return; }
        var hit=HITS.remove(target);
        if(hit==null || SETTLED.contains(target)) return;
        var kill=resolveHit(event.getSource());
        if(kill==null || kill.owner()!=hit.owner() || kill.carrier()!=hit.carrier() || !kill.ref().equals(hit.ref())) return;
        SETTLED.add(target);
        var p=kill.owner();
        var server=p.getServer();
        String id=BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        int tier=MonsterTierRegistry.getTier(id);
        if(tier<=0) tier=MonsterTierRegistry.estimateTierFromHealth(target.getMaxHealth());
        final int before;
        final int after;
        try {
            var data=NativeMasteryData.get(server);
            before=data.read(p.getUUID()).level();
            after=data.credit(p.getUUID(),tier,id).level();
        } catch(IllegalStateException | IllegalArgumentException rejected) {
            return; // Unknown/malformed saved data is read-only; do not settle a second time.
        }
        com.maidweapon.port.network.NativeContractTooltipNetwork.syncMastery(p);
        int reward=com.maidweapon.port.config.NativeRules.killReward();
        if(kill.live()==null) NativeResonanceService.recoverStored(server,p.getUUID(),kill.carrier(),reward);
        else NativeResonanceService.recoverLive(server,p.getUUID(),kill.live(),reward);
        if(after>before) {
            var level=p.serverLevel();
            level.playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvents.PLAYER_LEVELUP,SoundSource.PLAYERS,1f,1f);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT,p.getX(),p.getY()+1,p.getZ(),50,1.5,1,1.5,.5);
            p.displayClientMessage(Component.translatable("maid_weapon.native.mastery.upgraded",after),true);
        }
    }

    private static void forget(ServerPlayer p) {
        HITS.values().removeIf(hit->hit.owner()==p);
        LAUNCHES.values().removeIf(launch->launch.attack().owner()==p);
        COMBAT.remove(p);
        com.maidweapon.port.resonance.NativeBondRecovery.forget(p);
        NativeEmblemCombat.forget(p.getUUID());
    }
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer p) forget(p);
    }
    public static void stop(ServerStoppedEvent event) {
        HITS.clear(); LAUNCHES.clear(); COMBAT.clear(); SETTLED.clear();
    }
    private NativeCombatCredits() {}
}
