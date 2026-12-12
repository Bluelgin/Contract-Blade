package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.challenge.BlackFoxNativeCombo;
import net.minecraft.network.chat.Component;
import com.maidweapon.port.network.BlackFoxFeedback;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Session/phase orchestration. Skill execution, movement and pure timing have separate owners. */
public final class BlackFoxController {
    private final BlackFoxCombatant actor;
    private final BlackFoxFight fight = new BlackFoxFight();
    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.maid_weapon.black_fox_boss"),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    private final BlackFoxActions actions;
    private final BlackFoxPhaseOne phaseOne;
    private final BlackFoxDefense defense;
    private final BlackFoxNativeCombo nativeCombo;
    private final BlackFoxDomainAttacks ranged;
    private final BlackFoxDimensionStrike dimensionStrike;
    private final BlackFoxCorruption corruption;
    private final BlackFoxBalance balance=new BlackFoxBalance();
    private final BlackFoxParryCredit parryCredit = new BlackFoxParryCredit();
    private final BlackFoxSealArray seals;
    public BlackFoxSealArray seals() { return seals; }
    private long blockedFeedback = -100;
    private boolean engaged;
    private int displayedMarks = -1, displayedStyle = -1;
    private int displayedSeals = -1;
    public static final int PARRY_PROTECTION_TICKS = 8;
    private long parryProtectedUntil = Long.MIN_VALUE;
    public BlackFoxController(BlackFoxCombatant actor) {
        this.actor = actor;
        nativeCombo = new BlackFoxNativeCombo(actor);
        ranged = new BlackFoxDomainAttacks(actor);
        actions = new BlackFoxActions(actor, fight, nativeCombo, ranged);
        dimensionStrike = new BlackFoxDimensionStrike(actions);
        phaseOne = new BlackFoxPhaseOne(actions, actor, dimensionStrike);
        defense = new BlackFoxDefense(actions, phaseOne);
        corruption = new BlackFoxCorruption(actor, fight, actions, ranged);
        seals = new BlackFoxSealArray(actor);
    }
    public BlackFoxNativeCombo nativeCombo() { return nativeCombo; }
    private BlackFoxShadowFight shadow() {
        return actor instanceof BlackFoxBossEntity fox ? fox.shadowFight() : null;
    }
    boolean shadowMode() { return shadow()!=null; }
    public void damageAccepted() {
        fight.wakeFaster();
    }
    public BlackFoxDomainAttacks ranged() { return ranged; }
    public BlackFoxDimensionStrike dimensionStrike() { return dimensionStrike; }
    public BlackFoxRiftCross riftCross() { return phaseOne.riftCross(); }
    void feedbackParry(ServerPlayer player, net.minecraft.world.entity.Entity incoming) {
        boolean credit = !corruption.finalStand() && !fight.offBalance()
                && (incoming == null || incoming == boss() ? parryCredit.accept(fight.skill(), fight.sequence(), fight.parryRound())
                : BlackFoxAttackOrigin.credit(incoming, parryCredit));
        if (credit) balance.parried(boss().level().getGameTime());
        pulse(player,credit ? 2 : 0);
        // The real native Guard already awards rank, animation and its own invulnerability.

        if (!fight.phaseTwo()) phaseOne.parried(boss().level().getGameTime());
        else corruption.parried();
        updateBar(player, false);
    }
    public BlackFoxFight fight() { return fight; }
    /** Presentation only, restricted to the nearby challenger. */
    public void impact(int strength) {
        var target = player();
        if (target != null && target.level() == boss().level() && target.distanceToSqr(boss()) <= 14 * 14) {
            BlackFoxEffects.heavyStrike(boss());
            pulse(target,Math.clamp(strength,0,5));
        }
    }
    void pulse(ServerPlayer player,int strength) {
        new BlackFoxFeedback(bar.getId(),0,0,0,boss().getId(),strength).send(player);
    }
    private void feedback(int marks,int style,int seals) {
        var state = new BlackFoxFeedback(bar.getId(),marks,style,seals,boss().getId(),-1);
        for (var viewer : bar.getPlayers()) state.send(viewer);
    }
    void hideBar(ServerPlayer player) {
        new BlackFoxFeedback(bar.getId(),0,-1,0,boss().getId(),-1).send(player);
        bar.removePlayer(player);
    }
    public void showBar(ServerPlayer player) { bar.addPlayer(player); updateBar(player, true); }
    private void updateBar(ServerPlayer player, boolean force) {
        if (shadowMode()) {
            int style = shadow().voidForm() ? (fight.skill()==BlackFoxFight.Skill.DEFEATED ? 4 : 3)
                    : corruption.finalStand() ? 2 : shadow().unbound() ? 1 : 0;
            int marks = fight.offBalance() ? BlackFoxBalance.REQUIRED : balance.progress();
            int remaining = seals.remaining();
            if (force || displayedStyle != style || displayedMarks!=marks || displayedSeals!=remaining) {
                displayedMarks=marks;
                displayedSeals=remaining;
                feedback(marks,style==3?1:Math.min(2,style),remaining);
                displayedStyle=style;
                bar.setName(Component.translatable(style==3 ? "maid_weapon.fox.shadow.void_name" : "entity.maid_weapon.black_fox_boss")
                        .append("  ·  ").append(Component.translatable("maid_weapon.fox.shadow.stage."+style)));
            }
            return;
        }
        int style = fight.offBalance() ? 2 : fight.phaseTwo() ? 1 : 0;
        int marks = fight.offBalance() ? BlackFoxBalance.REQUIRED : balance.progress();
        int remaining = seals.remaining();
        if (!force && marks == displayedMarks && style == displayedStyle && remaining == displayedSeals) return;
        displayedSeals = remaining;
        displayedMarks = marks; displayedStyle = style;
        bar.setName(Component.translatable("entity.maid_weapon.black_fox_boss"));
        feedback(marks,style,remaining);
    }
    public void close() {
        feedback(0,-1,0);
        if (shadowMode()) shadow().close();
        seals.close(); phaseOne.close(); corruption.close(); nativeCombo.stop(); parryProtectedUntil = Long.MIN_VALUE; bar.removeAllPlayers();
    }
    public BlackFoxCorruption corruption() { return corruption; }
    public float damageTaken(float amount) {
        if (shadowMode()) {
            if (((BlackFoxBossEntity)actor).shadowPattern()==BlackFoxShadowPattern.OPEN)
                return amount*BlackFoxSecondBlade.OPEN_DAMAGE;
            return shadow().recovering() ? amount : amount*.65f;
        }
        return fight.phaseTwo() && fight.skill() != BlackFoxFight.Skill.STAGGER ? amount * .7f : amount;
    }
    public boolean protects(ServerPlayer player) {
        return actor.challenger().equals(player.getUUID()) && boss().level() == player.level()
                && BlackFoxEncounters.registered(actor) && parryGuarded();
    }
    private boolean parryGuarded() { return boss().level().getGameTime() < parryProtectedUntil; }
    void protectParry() {
        parryProtectedUntil = boss().level().getGameTime() + PARRY_PROTECTION_TICKS;
    }
    private Mob boss() { return actor.body(); }
    private ServerPlayer player() { return BlackFoxEncounters.player(actor); }
    public void tick() {
        ServerPlayer player = player();
        if (!BlackFoxEncounters.registered(actor) || player == null || !player.isAlive()
                || player.level() != boss().level() || !FoxChallengeArena.contains(actor.arenaOrigin(), player.getX(), player.getY(), player.getZ())) {
            BlackFoxEncounters.retire(actor); return;
        }
        if (fight.skill() == BlackFoxFight.Skill.DEFEATED) {
            if (shadowMode()) {
                shadow().settlePurified();
                // The fight is already won; let her reappear before she speaks.
                if (fight.age() == BlackFoxVoidBeat.RESCUE + 6) {
                    for (var member : BlackFoxEncounters.members(actor))
                        if (BlackFoxEncounters.member(actor, member))
                            member.sendSystemMessage(Component.translatable("maid_weapon.fox.shadow.rescued"));
                }
            }
            boss().setDeltaMovement(Vec3.ZERO); fight.advance(); synchronize();
            if (fight.finished()) BlackFoxEncounters.retire(actor);
            return;
        }
        if (shadowMode()) {
            fight.advance();
            if (corruption.finalStand()) {
                shadow().holdPossessed();
                corruption.tickShadowTether();
            } else shadow().tick(player);
            float cap=shadow().voidForm() ? BlackFoxVoidBeat.health(boss().getMaxHealth()) : boss().getMaxHealth();
            bar.setProgress(corruption.finalStand() ? 0 : Math.clamp(boss().getHealth()/cap,0,1));
            updateBar(player,false);
            synchronize();
            actions.clamp();
            return;
        }
        if (!engaged) {
            actions.face(player.position());
            if (boss().distanceTo(player) > 22) { synchronize(); return; }
            engaged = true;
            for (var member:BlackFoxEncounters.members(actor)) member.sendSystemMessage(Component.translatable("maid_weapon.fox.boss.warning"));
            BlackFoxEffects.tell(boss(), false);
        }
        fight.updatePhase(boss().getHealth(), boss().getMaxHealth());
        bar.setProgress(corruption.finalStand() ? 0 : Math.max(0, boss().getHealth() / boss().getMaxHealth()));
        updateBar(player, false);
        fight.advance();
        if (!corruption.finalStand() && seals.begin(player)) { phaseOne.close(); ranged.clear(); nativeCombo.stop(); }
        seals.tick(player);
        if (!fight.nativeComboSkill()) nativeCombo.stop();
        if (corruption.finalStand()) corruption.tick(player);
        else phaseOne.tick(player);
        if(fight.skill() != BlackFoxFight.Skill.SEAL_ARRAY && balance.take() && !corruption.finalStand()) {
            phaseOne.close(); ranged.clear(); nativeCombo.stop(); fight.loseBalance();
            boss().setDeltaMovement(Vec3.ZERO); BlackFoxEffects.breakMomentum(boss()); pulse(player,3);
            updateBar(player, true);
            player.displayClientMessage(Component.translatable("maid_weapon.fox.boss.balance_break"), true);
        }
        if (!fight.phaseTwo() && fight.finished() && fight.skill() != BlackFoxFight.Skill.APPROACH
                && fight.skill() != BlackFoxFight.Skill.DEFEATED) {
            var completed = fight.skill(); long sequence = fight.sequence();
            boolean failed = fight.complete();
            nativeCombo.stop();
            phaseOne.completed(completed, sequence, player);
            if (failed) BlackFoxEffects.tell(boss(), false);
        }
        synchronize();
        actions.clamp();
    }
    public boolean parryNative(ServerPlayer player) {
        return actions.parry(player);
    }
    public boolean parryNative(ServerPlayer player, net.minecraft.world.entity.Entity incoming) {
        return actions.parryProjectile(player, incoming);
    }
    public boolean intercept(DamageSource source) {
        if(shadowMode()) return corruption.finalStand() || shadow().blocks();
        if(corruption.finalStand()) return true;
        if (seals.active()) {
            if (boss().level().getGameTime() - blockedFeedback >= 8 && source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker) {
                blockedFeedback = boss().level().getGameTime(); BlackFoxEffects.contact(boss(), attacker, true);
            }
            return true;
        }
        if (fight.skill() == BlackFoxFight.Skill.DIMENSION_STRIKE && BlackFoxDimensionTimeline.submerged(fight.age())) return true;
        if (fight.phaseTwo() && !BlackFoxDamagePolicy.bladeMelee(source, boss())) return true;
        // Both sides are protected during the clash itself, including already-emitted player slashes.
        if (parryGuarded() && !fight.offBalance()) return true;
        if (fight.skill() == BlackFoxFight.Skill.TRANSITION) return true;
        if (defense.protectedNow()) return true;
        if (corruption.retaliate(source)) return true;
        if (defense.counter(source)) return true;
        if (!fight.guard() || source.getEntity() == null || !actions.front(source.getEntity().position())) return false;
        if (boss().level().getGameTime() - blockedFeedback >= 4) {
            blockedFeedback = boss().level().getGameTime();
            if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker)
                BlackFoxEffects.contact(boss(), attacker, false);
        }
        return true;
    }
    public void landedHit(float damage) {
        if (!fight.phaseTwo()) phaseOne.pressured(boss().level().getGameTime());
        var before = fight.skill(); fight.hit(damage);
        if (before != fight.skill()) { BlackFoxEffects.tell(boss(), true); synchronize(); }
    }
    public void defeat(DamageSource source) {
        if(fight.skill()==BlackFoxFight.Skill.DEFEATED) return;
        if(shadowMode()) {
            var target=player();
            if(target==null) return;
            if(shadow().voidForm()) {
                // The model changes but the arena and original blade are tied to this encounter.
                // Restore a living scope before verifying the lethal hit and persisting victory.
                boss().setHealth(1);
                if(BlackFoxEncounters.confirmVoidVictory((BlackFoxBossEntity)actor,source))
                    finishDefeat(boss().position());
            } else if(!shadow().unbound()) {
                // A large hit cannot bypass the established phase-two reveal.
                boss().setHealth(boss().getMaxHealth()*.49f);
                shadow().phase(BlackFoxShadowPattern.IDLE);
                shadow().tick(target);
            } else {
                boss().setHealth(BlackFoxVoidBeat.health(boss().getMaxHealth()));
                shadow().manifest();
            }
            return;
        }
        // The legacy duel still uses its original last stand.
        lastStand();
    }
    private void lastStand() {
        if(corruption.finalStand() || fight.skill()==BlackFoxFight.Skill.DEFEATED) return;
        seals.close(); balance.clear(); phaseOne.close(); nativeCombo.stop();
        if(!fight.phaseTwo()) {
            fight.beginFinalStand();
            if (!shadowMode()) corruption.begin();
        }
        // Keep the body alive internally while presenting its combat health as exhausted.
        boss().setHealth(1); bar.setProgress(0);
        var target=player();
        if(target!=null) {
            if (shadowMode()) {
                shadow().phase(BlackFoxShadowPattern.TETHER);
                corruption.startShadowTether();
            } else corruption.startUltimate(target);
        }
    }
    void finishDefeat(Vec3 knot) {
        if (fight.skill() == BlackFoxFight.Skill.DEFEATED) return;
        fight.start(BlackFoxFight.Skill.DEFEATED);
        if (shadowMode()) shadow().release(knot);
        seals.close();
        phaseOne.close();
        corruption.close();
        nativeCombo.stop();
        boss().setHealth(1); boss().setDeltaMovement(Vec3.ZERO); bar.setProgress(0);
        var player = player();
        if (player != null) {
            BlackFoxEncounters.markDefeated(actor);
            if (shadowMode()) {
                feedback(0, -1, 0);
                bar.removeAllPlayers();
            }
            else player.sendSystemMessage(Component.translatable("maid_weapon.fox.boss.defeated"));
        }
        BlackFoxEffects.tell(boss(), true); synchronize();
    }
    private void synchronize() {
        if (shadowMode()) {
            actor.sync(fight.skill()==BlackFoxFight.Skill.DEFEATED ? BlackFoxFight.Motion.DEFEATED
                    : boss().getDeltaMovement().horizontalDistance()>.05 ? BlackFoxFight.Motion.WALK
                    : BlackFoxFight.Motion.READY, shadow().unbound());
            return;
        }
        var motion = fight.nativeComboSkill() ? nativeCombo.motion()
                : fight.skill() == BlackFoxFight.Skill.APPROACH && engaged
                && boss().getDeltaMovement().horizontalDistance() > .05 ? BlackFoxFight.Motion.WALK : fight.motion();
        actor.sync(motion, fight.phaseTwo());
    }

}

