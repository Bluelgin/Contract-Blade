package com.maidweapon.port.fox.challenge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

/** Real original combat entity and breakable objectives; no saved bosses, spawn eggs or public entry. */
public final class BlackFoxBossCompat{
    private static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(Registries.ENTITY_TYPE,"maid_weapon");
    static final DeferredHolder<EntityType<?>,EntityType<BlackFoxBossEntity>> BOSS=TYPES.register("black_fox_boss",()->EntityType.Builder.of(BlackFoxBossEntity::new,MobCategory.MONSTER).sized(.65f,1.8f).clientTrackingRange(12).updateInterval(1).noSave().fireImmune().build("maid_weapon:black_fox_boss"));
    static final DeferredHolder<EntityType<?>,EntityType<BlackFoxCoreEntity>> CORE=TYPES.register("black_fox_core",()->EntityType.Builder.of(BlackFoxCoreEntity::new,MobCategory.MONSTER).sized(1.5f,1.5f).clientTrackingRange(12).updateInterval(1).noSave().fireImmune().build("maid_weapon:black_fox_core"));
    static final DeferredHolder<EntityType<?>,EntityType<BlackFoxMinorCutEntity>> MINOR=TYPES.register("black_fox_minor_cut",()->EntityType.Builder.of(BlackFoxMinorCutEntity::new,MobCategory.MISC).sized(.6f,.6f).clientTrackingRange(12).updateInterval(1).noSave().fireImmune().build("maid_weapon:black_fox_minor_cut"));
    static final DeferredHolder<EntityType<?>,EntityType<BlackFoxSwordActorEntity>> HUNTER=TYPES.register(
        "black_fox_sword_actor",()->EntityType.Builder.of(BlackFoxSwordActorEntity::new,MobCategory.MISC)
            .sized(.6f,1.8f).clientTrackingRange(8).updateInterval(2).noSave().fireImmune().build("maid_weapon:black_fox_sword_actor"));
    static final DeferredHolder<EntityType<?>,EntityType<BlackFoxSwordCoreVisualEntity>> SWORD_CORE_VISUAL=TYPES.register(
        "black_fox_sword_core_visual",()->EntityType.Builder.of(BlackFoxSwordCoreVisualEntity::new,MobCategory.MISC)
            .sized(.2f,.2f).clientTrackingRange(12).updateInterval(2).noSave().noSummon().fireImmune()
            .build("maid_weapon:black_fox_sword_core_visual"));
    public static void register(IEventBus bus){TYPES.register(bus);BlackFoxShadowSound.EVENTS.register(bus);bus.addListener(BlackFoxBossCompat::attributes);BlackFoxRuntimeEvents.register();BlackFoxChallengeLifecycle.register();NativeBlackFoxSwordArt.register(bus);}
    private static void attributes(EntityAttributeCreationEvent event) {
        // SlashBlade 2.2.1 reads this otherwise player-only attribute on every native B attack.
        event.put(BOSS.get(),BlackFoxBossEntity.bossAttributes().add(Attributes.SWEEPING_DAMAGE_RATIO).build());
        event.put(CORE.get(),BlackFoxCoreEntity.attributes().build());
        event.put(HUNTER.get(),Mob.createMobAttributes().add(Attributes.ATTACK_DAMAGE,8)
                .add(Attributes.SWEEPING_DAMAGE_RATIO).build());
    }
    static BlackFoxBossEntity spawn(ServerPlayer player,BlockPos origin){
        return (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")) ? spawn(player, origin, false) : null;
    }
    static BlackFoxBossEntity spawnTrial(ServerPlayer player, BlockPos origin) {
        if (!BlackFoxChallengeLifecycle.admissionEnabled() && !(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify"))) return null;
        return spawn(player, origin, true);
    }
    private static BlackFoxBossEntity spawn(ServerPlayer player, BlockPos origin, boolean shrineTrial) {
        if (BlackFoxEncounters.get(player) != null) return null;
        var boss=BOSS.get().create(player.serverLevel());if(boss==null)return null;
        boss.initialize(player,origin);
        if(shrineTrial) boss.enableShadow();
        if(!player.serverLevel().addFreshEntity(boss))return null;
        try{if(BlackFoxEncounters.register(boss,player,shrineTrial))return boss;}
        catch(RuntimeException rejected){boss.discard();throw rejected;}
        boss.discard();return null;
    }
    static BlackFoxCoreEntity spawnCore(BlackFoxCombatant owner,Vec3 at){
        if(!BlackFoxEncounters.registered(owner))return null;
        var e=CORE.get().create(owner.body().level());if(e==null)return null;
        e.initialize(owner);e.setPos(at);return owner.body().level().addFreshEntity(e)?e:null;
    }
    static BlackFoxCoreEntity spawnTether(BlackFoxCombatant owner,Vec3 at){
        if(!BlackFoxEncounters.registered(owner))return null;
        var e=CORE.get().create(owner.body().level()); if(e==null)return null;
        e.initializeTether(owner); e.setPos(at); return owner.body().level().addFreshEntity(e)?e:null;
    }
    static BlackFoxCoreEntity spawnSeal(BlackFoxCombatant owner,Vec3 at,int slot){
        if(!BlackFoxEncounters.registered(owner))return null;
        var e=CORE.get().create(owner.body().level());if(e==null)return null;
        e.initializeSeal(owner,slot);e.setPos(at);return owner.body().level().addFreshEntity(e)?e:null;
    }
    static BlackFoxMinorCutEntity spawnMinorCut(BlackFoxCombatant owner,Vec3 at,Vec3 velocity){
        var scope=NativeBlackCombatScope.forActor(owner.body());if(scope==null)return null;
        var e=MINOR.get().create(owner.body().level());if(e==null)return null;
        e.setOwner(owner.body());e.setPos(at);e.setDeltaMovement(velocity);BlackFoxAttackOrigin.stamp(e,owner.combat().fight());
        return scope.publish(e)?e:null;
    }
    private BlackFoxBossCompat(){}
}
