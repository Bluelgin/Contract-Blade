package com.maidweapon.port.mastery;

import com.maidweapon.port.compat.NativeWeaponProviders;
import com.maidweapon.port.config.ContractRulesConfig;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.NativeBaubleCapabilities;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** An equipped emblem augments the owner's ordinary, authorized hit once; never emits its own damage. */
public final class NativeEmblemCombat {
    private static final Map<LivingEntity,Map<UUID,Long>> WINDOWS=new WeakHashMap<>();

    static float bonus(int level,int favorability,double override,double perLevel,double maxBonus,double base,double slope){
        if(level<1||level>10||favorability<0||favorability>384)return 0;
        double mastery=override>=0?override:(level-1)*perLevel+(level==10?maxBonus:0);
        double value=mastery*(base+(favorability/384.0)*slope);
        return Double.isFinite(value)?(float)Math.max(0,value):0;
    }

    /** Birth-time eligibility only; the authoritative launcher, ticket and carrier are rechecked at impact. */
    static boolean ordinaryProjectile(Projectile shot,ItemStack carrier){
        var ref=NativeChannelService.displayReference(carrier);
        if(ref==null||!NativeCarriers.formalWeapon(carrier))return false;
        if(shot instanceof AbstractArrow arrow && (carrier.getItem() instanceof BowItem || carrier.getItem() instanceof CrossbowItem)){
            // 1.21 supplies the actual firing item's copy; an unrelated offhand/ability shot is not a bow attack.
            var fired=arrow.getWeaponItem();
            return fired!=null&&fired.is(carrier.getItem())&&ref.equals(NativeChannelService.displayReference(fired));
        }
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType());
        return switch(id.getNamespace()){
            case "slashblade" -> id.getPath().equals("slash_effect")&&NativeSlashBladeSupport.isBlade(carrier);
            case "tacz" -> id.getPath().equals("bullet")&&NativeWeaponProviders.classify(carrier)==NativeWeaponProviders.Kind.TACZ;
            // A compatible TLM Spell or cross-provider catalyst may cast an Iron's/Goety projectile.
            case "irons_spellbooks","goety" -> NativeWeaponProviders.isMagic(NativeWeaponProviders.classify(carrier));
            default -> false; // Special attacks, summoned swords and unowned magic do not borrow the held weapon.
        };
    }

    private static boolean protectedTarget(LivingEntity target){
        if(target.isInvulnerable())return true;
        var namespace=BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace();
        // Vanilla bosses retain the original native hurt pipeline. Do not widen modded boss damage
        // until their 1.21 phase/cap adapters are verified, including providers with untagged bosses.
        return !namespace.equals("minecraft")&&(target.getType().is(Tags.EntityTypes.BOSSES)
                ||namespace.equals("maid_weapon")||namespace.equals("cataclysm")
                ||namespace.equals("goety")||namespace.equals("legendary_monsters"));
    }

    public static void incoming(LivingIncomingDamageEvent event){
        var target=event.getEntity();
        if(target.level().isClientSide||event.isCanceled()||!Float.isFinite(event.getAmount())||event.getAmount()<=0||protectedTarget(target))return;
        var attack=NativeCombatCredits.forEmblem(event.getSource());
        if(attack==null||attack.owner()==target||attack.live()!=null||!NativeCarriers.formalWeapon(attack.carrier()))return;
        var owner=attack.owner();var server=owner.getServer();
        int favorability=NativeBaubleCapabilities.storedEmblemFavorability(server,attack.ref());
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

    static void forget(UUID owner){WINDOWS.values().forEach(window->window.remove(owner));}
    public static void stop(ServerStoppedEvent event){WINDOWS.clear();}
    private NativeEmblemCombat(){}
}
