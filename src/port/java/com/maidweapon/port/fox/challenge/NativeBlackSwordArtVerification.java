package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.network.ContractTooltipSnapshot.Kind;
import com.maidweapon.port.network.NativeFoxTooltipVerification;
import com.maidweapon.port.domain.resonance.SpiritCosts;
import com.mojang.logging.LogUtils;
import java.util.IdentityHashMap;
import java.util.Map;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import mods.flammpfeil.slashblade.entity.EntityDrive;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;

/** Optional dedicated-server acceptance of the native SlashBlade charge and real projectile hit. */
final class NativeBlackSwordArtVerification {
    private static final class Trial {
        final ServerPlayer owner;
        final Husk target;
        final ItemStack blade;
        final ItemStack white;
        final float health;
        final net.minecraft.world.phys.Vec3 targetPos, bystanderPos;
        final long expires;
        final int paid;
        boolean sawPaidVolley;
        boolean switched;
        float comboHealth, bystanderHealth;
        Husk bystander;
        final java.util.Set<String> stages = new java.util.HashSet<>();
        long comboExpires;
        Trial(ServerPlayer owner, Husk target, ItemStack blade, ItemStack white, long expires, int paid) {
            this.owner = owner; this.target = target; this.blade = blade; this.white = white;
            this.health = target.getHealth(); this.expires = expires; this.paid = paid;
            targetPos = target.position();
            bystanderPos = targetPos.add(0,0,1.5);
        }
    }
    private static int cost(SpiritCosts.Action action) {
        return SpiritCosts.scaledPoints(NativeRules.resonance().maximum(), action.basisPoints);
    }
    private static final Map<MinecraftServer, Trial> TRIALS = new IdentityHashMap<>();
    private static final Map<MinecraftServer, GrowthTrial> GROWTH = new IdentityHashMap<>();
    private static final class GrowthTrial {
        final ServerPlayer owner;
        final Husk target;
        final ItemStack blade;
        final ItemStack white;
        final long expires;
        final net.minecraft.world.phys.Vec3 position;
        final java.util.Set<Float> rotations = new java.util.HashSet<>();
        boolean nativeDriveHit, wavePair;
        GrowthTrial(Trial earlier) {
            owner=earlier.owner; target=earlier.target; blade=earlier.blade; white=earlier.white;
            expires=owner.level().getGameTime()+110; position=target.position();
        }
    }
    private static final ResourceLocation NONE = ResourceLocation.parse("slashblade:none");

    static void start(ServerPlayer owner, ServerPlayer foreign, ItemStack original, BlockPos anchor) {
        require((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")), "sword-art fixture is isolated");
        var server = owner.getServer();
        if (TRIALS.containsKey(server)) return;
        ItemStack white=owner.getMainHandItem().copy();
        ItemStack blade = original.copy();
        var access = BladeStateAccess.of(blade).orElseThrow();
        access.setSlashArtsKey(BlackFoxSwordCoreGrowth.ABILITY);
        access.setProudSoulCount(100);
        access.setComboSeq(NONE);
        owner.setItemInHand(InteractionHand.MAIN_HAND, blade);
        NativeFoxTooltipVerification.check(owner,foreign,blade,Kind.BLACK,true);
        var forged = blade.copy();
        foreign.setItemInHand(InteractionHand.MAIN_HAND, forged);
        NativeBlackFoxSwordArt.refreshWeapon(foreign);
        require(attackModifier(foreign)==null,"foreign original copy receives no weapon growth modifier");
        require(NONE.equals(BladeStateAccess.of(forged).orElseThrow().doChargeAction(foreign, 60))
                && !NativeBlackFoxSwordArt.active(foreign), "foreign exact copy cannot deploy");
        var level = owner.serverLevel();
        double x = (anchor.getX() & ~15) + 7.5, y = anchor.getY() + 55, z = (anchor.getZ() & ~15) + 4.5;
        owner.moveTo(x,y,z,0,0);
        var victim = EntityType.HUSK.create(level);
        require(victim != null, "native target");
        victim.setNoAi(true);
        victim.setNoGravity(true);
        victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        victim.setHealth(1000);
        victim.setPersistenceRequired();
        victim.moveTo(x,y,z+5,180,0);
        require(level.addFreshEntity(victim),"publish actual hostile at the native shot position");
        int before = NativeResonanceService.currentStored(server,owner.getUUID(),blade);
        require(before >= 50, "stored native resonance");
        require(NativeBlackFoxSwordArt.DEPLOY.equals(access.doChargeAction(owner,60))
                && NativeBlackFoxSwordArt.active(owner) && access.getProudSoulCount() == 80
                && NativeResonanceService.currentStored(server,owner.getUUID(),blade) == before - cost(SpiritCosts.Action.BLACK_SUMMON),
                "native charge selects and commits once, paying both real pools");
        int paid = NativeResonanceService.currentStored(server,owner.getUUID(),blade);
        require(NONE.equals(access.doChargeAction(owner,60)) && access.getProudSoulCount() == 80
                && paid == NativeResonanceService.currentStored(server,owner.getUUID(),blade),
                "same-tick release cannot double-pay or replace the core");
        TRIALS.put(server,new Trial(owner,victim,blade,white,level.getGameTime()+95,paid));
    }

    static void tick(ServerTickEvent.Post event) {
        var trial = TRIALS.get(event.getServer());
        if (trial == null) {
            var growth = GROWTH.get(event.getServer());
            if (growth != null) verifyGrowth(event.getServer(), growth);
            return;
        }
        var p = trial.owner;
        if (trial.switched) {
            // Keep the selection fixture stationary; native attacks can apply displacement independently of knockback.
            trial.target.setPos(trial.targetPos);
            trial.target.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            if (trial.bystander!=null) {
                trial.bystander.setPos(trial.bystanderPos);
                trial.bystander.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        }
        NativeBlackFoxSwordArt.tick(p);
        if (trial.switched) {
            verifyCombo(event.getServer(),trial);
            return;
        }
        if (!trial.sawPaidVolley && NativeBlackFoxSwordArt.shots(p) > 0) {
            require(NativeBlackFoxSwordArt.shots(p) > 1
                    && NativeResonanceService.currentStored(p.getServer(),p.getUUID(),trial.blade)
                       == trial.paid - cost(SpiritCosts.Action.BLACK_UPKEEP),
                    "all native shots in one volley share exactly one original upkeep payment");
            trial.sawPaidVolley = true;
        }
        if (trial.target.getHealth() < trial.health) {
            require(trial.sawPaidVolley, "only a paid volley can register the hit");
            var mastery = com.maidweapon.port.mastery.NativeMasteryData.get(p.getServer());
            // Actual persisted progression API on a disposable fixture; no gameplay shortcut.
            for (int i=0; i<12 && mastery.read(p.getUUID()).level()<5; i++)
                mastery.credit(p.getUUID(),5,"minecraft:ender_dragon");
            require(mastery.read(p.getUUID()).level()==5,"fixture has Lv5 Combo B");
            // Do not switch first: the already-active formation must observe a level-up on its own.
            if (!NativeBlackFoxSwordArt.activeFeature(p,BlackFoxSwordCoreGrowth.COMBO)) {
                require(p.level().getGameTime()<trial.expires,"summoned core did not follow owner mastery");
                return;
            }
            var state = BladeStateAccess.of(trial.blade).orElseThrow();
            state.setComboSeq(NONE);
            int before = NativeResonanceService.currentStored(p.getServer(),p.getUUID(),trial.blade);
            require(NativeBlackFoxSwordArt.SWITCH.equals(state.doChargeAction(p,60))
                    && state.getProudSoulCount()==50
                    && NativeResonanceService.currentStored(p.getServer(),p.getUUID(),trial.blade)==before,
                    "Lv5 native switch costs thirty souls and no extra resonance");
            state.setComboSeq(NONE);
            state.doChargeAction(p,60);
            require(state.getProudSoulCount()==50,"same-tick switch cannot double-pay");
            require(NativeBlackFoxSwordArt.shots(p)==0,"switch removed previous barrage shots");
            trial.comboHealth = trial.target.getHealth();
            trial.comboExpires = p.level().getGameTime()+160;
            trial.switched = true;
        } else if (p.level().getGameTime() >= trial.expires) {
            trial.target.discard();
            NativeBlackFoxSwordArt.clear(p);
            TRIALS.remove(event.getServer());
            LogUtils.getLogger().error("NATIVE_SHRINE_FAIL: paid Black Fox charge did not damage the native hostile target");
        }
    }
    private static void verifyCombo(MinecraftServer server, Trial trial) {
        var p = trial.owner;
        var hunters = NativeBlackFoxSwordArt.hunters(p);
        require(hunters.size()<=1,"Lv5 allows exactly one hunter");
        if (!hunters.isEmpty()) {
            var primary = hunters.getFirst().victim();
            require(primary==trial.target,"fixture selected "+primary.getType()+" at "+primary.position()
                    +" (bystander: "+(primary==trial.bystander)+") instead of expected "+trial.target.position()
                    +" hp="+trial.target.getHealth()+" removed="+trial.target.isRemoved()+" stages="+trial.stages);
            if (trial.bystander==null) {
                trial.bystander = EntityType.HUSK.create(p.serverLevel());
                require(trial.bystander!=null,"second real hostile");
                trial.bystander.setNoAi(true);
                trial.bystander.setNoGravity(true);
                trial.bystander.setPersistenceRequired();
                trial.bystander.moveTo(trial.bystanderPos);
                require(p.serverLevel().addFreshEntity(trial.bystander),"publish neighboring hostile after primary assignment");
                trial.bystanderHealth = trial.bystander.getHealth();
            }
            var stage = hunters.getFirst().stage();
            if (stage!=null) trial.stages.add(stage.getPath());
        }
        var state = BladeStateAccess.of(trial.blade).orElseThrow();
        require(!state.getComboSeq().getPath().startsWith("combo_b"),"proxy must not run Combo B on owner");
        require(trial.bystander==null || trial.bystander.getHealth()==trial.bystanderHealth,"Combo B damaged a nearby unselected hostile");
        if (java.util.stream.IntStream.rangeClosed(1,7).allMatch(i -> trial.stages.contains("combo_b"+i)) && trial.target.getHealth()<trial.comboHealth) {
            state.setComboSeq(NONE);
            require(NativeBlackFoxSwordArt.SWITCH.equals(state.doChargeAction(p,60)) && state.getProudSoulCount()==20
                    && NativeBlackFoxSwordArt.hunters(p).isEmpty()
                    && hunters.stream().allMatch(h -> h.isRemoved() && h.shots()==0),
                    "second native switch clears hunter and captured projectiles");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            NativeBlackFoxSwordArt.tick(p);
            require(!NativeBlackFoxSwordArt.active(p) && NativeBlackFoxSwordArt.shots(p)==0,
                    "loss of original blade clears active formation");
            if (trial.bystander!=null) trial.bystander.discard();
            TRIALS.remove(server);
            LogUtils.getLogger().info("NATIVE_BLACK_PLAYER_COMBO_PASS: Lv5 native B1-B7, scoped real damage, 30 souls once per switch, no extra resonance, hunter cleanup");
            LogUtils.getLogger().info("NATIVE_BLACK_SWORD_ART_PASS: native charge, real souls/resonance, hostile projectile hit, foreign denial, cleanup");
            startGrowth(server,trial);
        } else if (p.level().getGameTime()>=trial.comboExpires) {
            trial.target.discard();
            if (trial.bystander!=null) trial.bystander.discard();
            NativeBlackFoxSwordArt.clear(p);
            TRIALS.remove(server);
            LogUtils.getLogger().error("NATIVE_SHRINE_FAIL: Combo B stages {}, target health before={}, now={}",
                    trial.stages, trial.comboHealth, trial.target.getHealth());
        }
    }

    private static void startGrowth(MinecraftServer server, Trial trial) {
        var p=trial.owner;
        var mastery=com.maidweapon.port.mastery.NativeMasteryData.get(server);
        for(int i=0;i<28 && mastery.read(p.getUUID()).level()<10;i++)
            mastery.credit(p.getUUID(),5,i%2==0?"minecraft:ender_dragon":"minecraft:wither");
        require(mastery.read(p.getUUID()).level()==10,"disposable growth fixture reached real Lv10");
        // The replay check moved the fake owner to the stand after the anchored Lv1 cast.
        // A Lv10 Core instead follows the owner, so place them back at the elevated target fixture.
        var at = trial.targetPos.add(0,0,-5);
        p.moveTo(at.x, at.y, at.z,0,0);
        p.setItemInHand(InteractionHand.MAIN_HAND,trial.blade);
        NativeResonanceService.recoverStored(server,p.getUUID(),trial.blade,NativeRules.resonance().maximum());
        var state=BladeStateAccess.of(trial.blade).orElseThrow();
        state.setProudSoulCount(100);
        state.setComboSeq(NONE);
        require(NativeBlackFoxSwordArt.DEPLOY.equals(state.doChargeAction(p,60)) && NativeBlackFoxSwordArt.active(p),
                "Lv10 deploy through native charge");
        NativeBlackFoxSwordArt.refreshWeapon(p);
        var modifier=attackModifier(p);
        require(modifier!=null && modifier.amount()==2,"Lv10 confirmed owner gets the Forge held damage modifier");
        NativeBlackFoxSwordArt.refreshWeapon(p);
        require(attackModifier(p)==modifier,"repeated held refresh does not stack or replace the same modifier");
        GROWTH.put(server,new GrowthTrial(trial));
    }

    static void landed(LivingDamageEvent.Post event) {
        if (!(event.getEntity().level() instanceof net.minecraft.server.level.ServerLevel level)
                || event.getNewDamage()<=0) return;
        var trial=GROWTH.get(level.getServer());
        if (trial==null || trial.target!=event.getEntity()) return;
        var source=NativeBlackCombatScope.currentProjectile();
        if (source==null) source=event.getSource().getDirectEntity();
        if (source instanceof EntityDrive drive
                && NativeBlackFoxSwordArt.liveShots(trial.owner).contains(drive)) trial.nativeDriveHit=true;
    }

    private static void verifyGrowth(MinecraftServer server,GrowthTrial trial) {
        trial.target.setPos(trial.position);
        trial.target.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        NativeBlackFoxSwordArt.tick(trial.owner); // fake player does not receive PlayerTickEvent
        int waves=0;
        for (var shot:NativeBlackFoxSwordArt.liveShots(trial.owner)) {
            if (!(shot instanceof EntityDrive drive)) continue;
            trial.rotations.add(drive.getRotationRoll());
            if (drive.getRotationRoll()==90f && drive.tickCount<=1) waves++;
        }
        trial.wavePair |= waves==2;
        if (trial.rotations.containsAll(java.util.Set.of(0f,-90f,90f)) && trial.wavePair && trial.nativeDriveHit) {
            trial.target.discard();
            trial.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            NativeBlackFoxSwordArt.refreshWeapon(trial.owner);
            NativeBlackFoxSwordArt.tick(trial.owner);
            require(!NativeBlackFoxSwordArt.active(trial.owner) && NativeBlackFoxSwordArt.liveShots(trial.owner).isEmpty()
                    && attackModifier(trial.owner)==null,"sheathed original retires all variants and clears held bonus");
            GROWTH.remove(server);
            com.maidweapon.port.fox.NativeFoxGrowthVerification.dualAndOath(trial.owner,trial.blade,trial.white);
            LogUtils.getLogger().info("NATIVE_BLACK_SWORD_GROWTH_PASS: native horizontal, vertical and both WaveEdge drives; real scoped Drive hit and cleanup");
        } else if (trial.owner.level().getGameTime()>=trial.expires) {
            trial.target.discard();
            NativeBlackFoxSwordArt.clear(trial.owner);
            GROWTH.remove(server);
            LogUtils.getLogger().error("NATIVE_SHRINE_FAIL: growth roll variants={}, WaveEdge pair={}, native Drive hit={}",trial.rotations,trial.wavePair,trial.nativeDriveHit);
        }
    }

    private static net.minecraft.world.entity.ai.attributes.AttributeModifier attackModifier(ServerPlayer owner) {
        return owner.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                .getModifier(NativeBlackFoxSwordArt.ATTACK);
    }

    private NativeBlackSwordArtVerification() { }
}
