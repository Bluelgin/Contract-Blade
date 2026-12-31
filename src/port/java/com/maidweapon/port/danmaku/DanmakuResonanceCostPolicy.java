package com.maidweapon.port.danmaku;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.domain.resonance.ResonanceRules.Payment;
import net.minecraft.server.level.ServerPlayer;
public final class DanmakuResonanceCostPolicy {
    public static int cost(DanmakuForm form){
        return scaled(NativeRules.resonance().maximum(),switch(form){case NEEDLE->6;case FLOWER->10;case GUARD->16;case FANTASY->32;});
    }
    public static int scaled(int capacity,int percent){
        if(capacity<=0||percent<=0||percent>100)return Integer.MAX_VALUE;
        return (int)Math.max(1L,((long)capacity*percent+99L)/100L);
    }
    public static boolean charge(ServerPlayer p,DanmakuForm form){
        var paid=NativeResonanceService.payStored(p.getServer(),p.getUUID(),p.getMainHandItem(),cost(form),NativeResonanceService.newAttempt());
        return paid==Payment.PAID||paid==Payment.WAIVED;
    }
    private DanmakuResonanceCostPolicy(){}
}
