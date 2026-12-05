package com.maidweapon.port.fox.challenge;

import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/** Original B1-B7 input and timeout driver, now typed against 1.21.1 native registries and components.
 * Native registered callbacks own animation and attack timing. Call only on the optional SlashBlade path.
 */
final class NativeBlackCombo implements AutoCloseable {
    private static final ResourceLocation NONE=ResourceLocation.parse("slashblade:none");
    private static final ResourceLocation STANDBY=ResourceLocation.parse("slashblade:standby");
    private final LivingEntity actor;
    private final Supplier<LivingEntity> target;
    private final BooleanSupplier allowed;
    private final Runnable beforeTick, cleanup;
    private final ItemStack blade;
    private ResourceLocation stage;
    private long lastTick=Long.MIN_VALUE,stageStartedAt;
    NativeBlackCombo(NativeBlackCombatScope scope,ItemStack blade){
        this(scope.actor(),blade,scope::challenger,scope::combo,scope::prune,scope::endCombo);
    }
    NativeBlackCombo(LivingEntity actor,ItemStack blade,Supplier<LivingEntity> target,BooleanSupplier allowed,
                     Runnable beforeTick,Runnable cleanup){
        this.actor=actor;this.blade=blade;this.target=target;this.allowed=allowed;
        this.beforeTick=beforeTick;this.cleanup=cleanup;
        if(BladeStateAccess.getData(blade).isEmpty()||actor.getMainHandItem()!=blade)
            throw new IllegalArgumentException("Native equipped blade required");
    }
    void start(Runnable authorize){
        stop();authorize.run();change(ResourceLocation.parse("slashblade:combo_b1"));
    }
    private ComboState resolve(ResourceLocation id){
        if(id==null||!id.getNamespace().equals("slashblade")||!(id.getPath().startsWith("combo_b")||id.equals(NONE)||id.equals(STANDBY)))
            throw new IllegalStateException("Unexpected native combo "+id);
        return java.util.Objects.requireNonNull(ComboStateRegistry.REGISTRY.get(id),"Missing registered combo "+id);
    }
    private void change(ResourceLocation next){
        resolve(next);stage=next;stageStartedAt=actor.level().getGameTime();
        var state=BladeStateAccess.of(blade).orElseThrow();
        state.updateComboSeq(actor,next);
        state.setTargetEntityId(target.get().getId());
    }
    void tick(){
        if(stage==null||stage.equals(NONE))return;
        if(!allowed.getAsBoolean()||actor.getMainHandItem()!=blade){stop();return;}
        var boss=actor;long now=boss.level().getGameTime();
        if(lastTick==now)return;lastTick=now;beforeTick.run();
        var state=BladeStateAccess.of(blade).orElseThrow();
        var combo=resolve(stage);long elapsed=state.getElapsedTime(boss);
        var next=combo.getNext(boss);
        if(stage.getPath().matches("combo_b[1-6]")&&next!=null&&!next.equals(stage)&&next.getPath().matches("combo_b[2-7]")){
            change(next);combo=resolve(stage);
        }else if(elapsed*50>combo.getTimeoutMS()){
            change(combo.getNextOfTimeout(boss));combo=resolve(stage);
        }
        if(stage.equals(NONE)){cleanup.run();return;}
        combo.tickAction(boss);
    }
    ResourceLocation stage(){return stage;}
    long stageStartedAt(){return stageStartedAt;}
    boolean finished(){return NONE.equals(stage);}
    void stop(){
        cleanup.run();
        if(stage!=null&&actor.getMainHandItem()==blade){
            BladeStateAccess.of(blade).ifPresent(s->{s.setComboSeq(STANDBY);s.setLastActionTime(actor.level().getGameTime());s.setTargetEntityId(-1);});
            actor.getPersistentData().remove("sb_yrot");
            actor.getPersistentData().remove("sb_yrot_prev");
        }
        stage=null;lastTick=Long.MIN_VALUE;stageStartedAt=0;
    }
    @Override public void close(){stop();}
}
