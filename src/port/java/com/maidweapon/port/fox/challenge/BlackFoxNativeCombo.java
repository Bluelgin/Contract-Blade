package com.maidweapon.port.fox.challenge;
import net.minecraft.world.entity.Entity;
/** Bridge from original choreography into the native registry driver. */
final class BlackFoxNativeCombo {
    private final BlackFoxCombatant actor;
    private NativeBlackCombo driver;
    private long lastCue=Long.MIN_VALUE;
    BlackFoxNativeCombo(BlackFoxCombatant actor){this.actor=actor;}
    void tick(){
        var scope=NativeBlackCombatScope.forActor(actor.body());
        if(scope==null||!scope.valid())return;
        if(driver==null){
            driver=new NativeBlackCombo(scope,actor.body().getMainHandItem());
            driver.start(()->scope.beginCombo(source->actor.combat().parryNative(scope.challenger(),source)));
        }
        driver.tick();
    }
    void cue(boolean upcoming){
        long now=actor.body().level().getGameTime();
        if(upcoming&&pursuing()&&(lastCue==Long.MIN_VALUE||now-lastCue>=6)){
            lastCue=now;BlackFoxEffects.ready(actor.body());
        }
    }
    boolean pursuing(){return driver!=null&&driver.stage()!=null&&driver.stage().getPath().matches("combo_b[1-7]");}
    int animationStage(){return pursuing()?driver.stage().getPath().charAt(7)-'0':0;}
    long stageStartedAt(){return driver==null?0:driver.stageStartedAt();}
    boolean finished(){return driver!=null&&driver.finished();}
    BlackFoxFight.Motion motion(){return switch(animationStage()){
        case 1->BlackFoxFight.Motion.CROSS;case 2,3,4,5,6->BlackFoxFight.Motion.RUSH;case 7->BlackFoxFight.Motion.FINISH;default->BlackFoxFight.Motion.READY;
    };}
    void stop(){if(driver!=null){driver.close();driver=null;}lastCue=Long.MIN_VALUE;}
}
