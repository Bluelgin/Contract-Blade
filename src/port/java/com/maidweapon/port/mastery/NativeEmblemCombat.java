package com.maidweapon.port.mastery;

import com.maidweapon.port.config.ContractRulesConfig;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.item.NativeContractSwordItem;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.NativeBaubleCapabilities;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** First production slice: ordinary native sword hits only, before vanilla reductions.
 * No extra hurt call, attribute mutation, resonance cost or inferred modded damage.
 * Optional projectile, boss and third-party adapters are deliberately not enabled.
 */
public final class NativeEmblemCombat {
    private static final Map<LivingEntity,Map<UUID,Long>> WINDOWS=new WeakHashMap<>();

    static float bonus(int level,int favorability,double override,double perLevel,double maxBonus,double base,double slope){
        if(level<1||level>10||favorability<0||favorability>384)return 0;
        double mastery=override>=0?override:(level-1)*perLevel+(level==10?maxBonus:0);
        double value=mastery*(base+(favorability/384.0)*slope);
        return Double.isFinite(value)?(float)Math.max(0,value):0;
    }

    public static void incoming(LivingIncomingDamageEvent event){
        var source=event.getSource();var target=event.getEntity();
        if(target.level().isClientSide||event.isCanceled()||!Float.isFinite(event.getAmount())||event.getAmount()<=0
            ||!source.is(DamageTypes.PLAYER_ATTACK)||!(source.getEntity() instanceof ServerPlayer owner)
            ||source.getDirectEntity()!=owner||!owner.isAlive()||owner.isSpectator()||owner.getServer()==null
            ||target==owner||!BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace().equals("minecraft")
            ||target.getType()==EntityType.WITHER||target.getType()==EntityType.ENDER_DRAGON)return;
        var carrier=owner.getMainHandItem();
        if(!(carrier.getItem() instanceof NativeContractSwordItem))return;
        var server=owner.getServer();
        var ref=NativeChannelService.selected(server,owner.getUUID(),carrier);
        if(ref==null)return;
        int favorability=NativeBaubleCapabilities.storedEmblemFavorability(server,ref);
        if(favorability<0)return;
        float extra;
        try{
            int level=NativeMasteryData.get(server).read(owner.getUUID()).level();
            double override=ContractRulesConfig.SPEC.isLoaded()?ContractRulesConfig.LEVELS[level].damage().get():-1;
            boolean configured=MaidWeaponConfig.SPEC.isLoaded();
            extra=bonus(level,favorability,override,
                configured?MaidWeaponConfig.LEVEL_DAMAGE_PER_LEVEL.get():1,
                configured?MaidWeaponConfig.LEVEL_MAX_BONUS.get():3,
                configured?MaidWeaponConfig.FAV_BASE_MULTIPLIER.get():1,
                configured?MaidWeaponConfig.FAV_SLOPE_MULTIPLIER.get():0.25);
        }catch(RuntimeException rejected){return;}
        float amount=event.getAmount()+extra;
        if(extra<=0||!Float.isFinite(amount)||amount<=event.getAmount())return;
        long now=server.overworld().getGameTime();
        var window=WINDOWS.computeIfAbsent(target,ignored->new HashMap<>());
        window.entrySet().removeIf(entry->entry.getValue()<=now);
        if(window.containsKey(owner.getUUID())||window.size()>=512)return;
        event.setAmount(amount);
        int ticks=ContractRulesConfig.SPEC.isLoaded()?ContractRulesConfig.GROWTH_HIT_WINDOW.get():10;
        window.put(owner.getUUID(),now+ticks);
    }

    public static void stop(ServerStoppedEvent event){WINDOWS.clear();}
    private NativeEmblemCombat(){}
}
