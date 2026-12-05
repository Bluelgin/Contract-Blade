package com.maidweapon.port.fox.challenge;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.molang.context.AnimationContext;
import net.minecraft.resources.ResourceLocation;

/** Client-only pose of an ordinary combat entity; no IMaid, model capability or work controller. */
final class BlackFoxBossPose extends AnimatableEntity<BlackFoxBossEntity> {
    private String previous;
    private long previousStart = Long.MIN_VALUE;
    BlackFoxBossPose(BlackFoxBossEntity entity) {
        super(entity, 60);
        addAnimationController(new AnimationController<>(this, "combat", 0, event -> {
            String name = animation(entity);
            var controller = event.getController();
            if (!name.equals(previous) || previousStart != startedAt(entity)) {
                previous = name; previousStart = startedAt(entity); controller.markNeedsReload();
            }
            controller.setAnimation(name.equals("contract_fox_boss.walk")
                    ? new AnimationBuilder().loop(name) : new AnimationBuilder().playAndHold(name));
            return PlayState.CONTINUE;
        }) {
            @Override public double adjustTick(double tick) {
                double fallback = super.adjustTick(tick);
                String expected = animation(entity);
                if (currentAnimation == null || !currentAnimation.animationName.equals(expected)
                        || animationState != com.github.tartaricacid.touhoulittlemaid.geckolib3.core.AnimationState.RUNNING) return fallback;
                double elapsed = entity.level().getGameTime() - startedAt(entity)
                        + net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
                if (expected.equals("contract_fox_boss.iaido")) {
                    elapsed = entity.skill()==BlackFoxFight.Skill.STANDING_IAIDO
                            ? BlackFoxStandingIaidoTimeline.animationTick((float)elapsed)
                            : BlackFoxIaidoTimeline.animationTick(
                                    BlackFoxDimensionTimeline.poseAge((float) elapsed));
                }
                return clipTick(elapsed, currentAnimation.animationLength,
                        expected.equals("contract_fox_boss.walk"));
            }
        });
        addAnimationController(new AnimationController<>(this, "tails", 0, event -> {
            event.getController().setAnimation(new AnimationBuilder().loop("contract_fox_boss.tails"));
            return PlayState.CONTINUE;
        }));
    }
    @Override public ResourceLocation getModelLocation() { return BlackFoxBossResources.MODEL; }
    @Override public ResourceLocation getTextureLocation() { return BlackFoxBossResources.TEXTURE; }
    @Override public ResourceLocation getAnimationFileLocation() { return BlackFoxBossResources.ANIMATION; }
    @Override protected boolean forceUpdate(AnimationEvent<?> event) {
        return !animation(entity).equals(previous) || previousStart != startedAt(entity);
    }
    private static String animation(BlackFoxBossEntity entity) {
        if (BlackFoxStandingIaidoTimeline.pose(entity.skill())) return "contract_fox_boss.iaido";
        return animation(entity.motion(), entity.onGround() && entity.getDeltaMovement().horizontalDistance() > .03,
                entity.comboStage());
    }
    private static long startedAt(BlackFoxBossEntity entity) {
        if (BlackFoxStandingIaidoTimeline.pose(entity.skill())) return entity.skillStartedAt();
        return entity.comboStage() > 0 ? entity.comboStartedAt() : entity.motionStartedAt();
    }
    static String animation(BlackFoxFight.Motion motion, boolean moving, int comboStage) {
        if (motion != BlackFoxFight.Motion.STAGGER && motion != BlackFoxFight.Motion.DEFEATED
                && comboStage >= 1 && comboStage <= 7) return "contract_fox_boss.combo_b" + comboStage;
        return animation(motion, moving);
    }
    static String animation(BlackFoxFight.Motion motion, boolean moving) {
        return "contract_fox_boss." + switch (motion) {
            case STAGGER -> "stagger"; case DEFEATED -> "defeated";
            default -> moving ? "walk" : "ready";
        };
    }
    static double clipTick(double elapsed, double length, boolean loop) {
        double time = Math.max(0, elapsed);
        return loop ? time % Math.max(.001, length) : Math.min(time, Math.max(0, length - .00001));
    }
    @Override public boolean setCustomAnimations(AnimationContext<?> context, AnimationEvent<?> event) {
        boolean updated = super.setCustomAnimations(context, event);
        var model = getCurrentModel();
        if (model != null) {
            var human = model.bones().get("AllBody");
            human.setScaleX(1); human.setScaleY(1); human.setScaleZ(1);
            var fox = model.bones().get("FOX");
            fox.setScaleX(0); fox.setScaleY(0); fox.setScaleZ(0);
            // Positional tracks must not leak into passive/Combo B poses after cancellation.
            if (!BlackFoxStandingIaidoTimeline.pose(entity.skill())) {
                var root = model.bones().get("Root");
                root.setPositionX(0); root.setPositionY(0); root.setPositionZ(0);
            }
        }
        if (model != null && entity.shadowMode()) poseShadow(model.bones());
        return updated;
    }

    private void poseShadow(java.util.Map<String,com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone> bones) {
        var p=entity.shadowPattern();
        float partial=net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        var t=entity.shadowAge(partial);
        double pull=0, twist=0, spread=0;
        switch (p) {
            case SWEEP -> { pull=ramp(0,18,t)*(1-ramp(24,38,t)); twist=pull*.92; spread=pull*.47; }
            case SNARE -> { pull=ramp(0,20,t)*(1-ramp(32,54,t)); twist=pull*.31; spread=pull*.60; }
            case HUNT -> { pull=ramp(7,25,t)*(1-ramp(36,56,t)); twist=-1.12*pull; spread=pull*.7; }
            case FOLD -> { pull=ramp(0,29,t)*(1-ramp(46,66,t)); twist=pull*.17; spread=pull*1.26; }
            case MAW -> {
                pull=ramp(0,32,t)*(1-ramp(54,84,t)); twist=pull*-.86;
                spread=.22+1.03*ramp(0,45,t);
            }
            case UNBOUND -> {
                var b=BlackFoxPossessionBeat.at(t);
                pull=.54*b.admit()+.88*b.reject()+.74*b.forced();
                spread=.4*b.admit()+1.24*b.reject()+1.41*b.forced()+.23*b.charge();
                twist=.43*b.admit()-.79*b.reject()+.61*b.forced();
            }
            case TETHER -> { pull=.54+.21*ramp(4,20,t); spread=.36; twist=-.40; }
            case RELEASE -> { spread=.32*(1-ramp(9,43,t)); pull=.52*(1-ramp(5,50,t)); }
            default -> spread=entity.shadowUnbound()?.36:.14;
        }
        double breath=Math.sin((entity.level().getGameTime()+partial)*.115);
        if (p!=BlackFoxShadowPattern.IDLE) {
            motion(bones,"UpperBody",-.26*pull,twist*.30,twist*.12);
            motion(bones,"LeftArm",-.99*pull,twist*.17,-.18-.79*pull);
            double throwOff=p==BlackFoxShadowPattern.UNBOUND ? BlackFoxPossessionBeat.at(t).reject() : 0;
            motion(bones,"RightArm",-(p==BlackFoxShadowPattern.SWEEP?.36:1.28)*pull,
                    twist*.54-.73*throwOff,.12+.62*pull+.66*throwOff);
            motion(bones,"LeftForeArm",-.46*pull,0,.62*pull);
            motion(bones,"RightForeArm",-.72*pull,0,-.46*pull);
            double nod=p==BlackFoxShadowPattern.UNBOUND
                    ? .40*ramp(20,35,t)-.59*ramp(41,46,t)+.33*ramp(49,56,t)
                      -.76*ramp(65,68,t)+.50*ramp(73,88,t)
                    : p==BlackFoxShadowPattern.TETHER?.28*ramp(3,16,t)
                    : p==BlackFoxShadowPattern.RELEASE?.23*(1-ramp(19,42,t)):0;
            motion(bones,"Head",.14*pull+nod,twist*-.33,.06*breath*pull);
        }
        motion(bones,"Tail",-.35*spread+.09*breath,0,.045*breath);
        motion(bones,"LeftSpirit_Tail",-.39*spread+.07*breath,-.57*spread,-.45*spread);
        motion(bones,"RightSpirit_Tail",-.43*spread-.05*breath,.57*spread,.45*spread);
        motion(bones,"Tail2",.13*spread,.12*breath,.06*breath);
        motion(bones,"LeftSpirit_Tail2",.25*spread,-.19*spread,.09*breath);
        motion(bones,"RightSpirit_Tail2",.25*spread,.19*spread,.09*breath);
    }
    private static double ramp(double a,double b,double t) {
        double u=Math.clamp((t-a)/(b-a),0,1);
        return u*u*(3-2*u);
    }
    private static void motion(java.util.Map<String,com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone> bones,
                               String name,double x,double y,double z) {
        var bone=bones.get(name);
        if(bone==null)return;
        var r=bone.geoBone().rotation();
        bone.setRotation((float)(r.x+x),(float)(r.y+y),(float)(r.z+z));
    }
}
