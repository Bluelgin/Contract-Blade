package com.maidweapon.port.fox.challenge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
final class BlackFoxGuardCompat{
    enum Result{NONE,BLOCK,JUST}
    static Result defend(ServerPlayer player,BlackFoxCombatant actor,Entity incoming){
        var scope=NativeBlackCombatScope.forActor(actor.body());
        if(scope==null||scope.challenger()!=player)return Result.NONE;
        return Result.valueOf(NativeBlackGuard.defend(scope,incoming==null?actor.body():incoming).name());
    }
    private BlackFoxGuardCompat(){}
}
