package com.maidweapon.port.fox.shrine;

import com.maidweapon.port.fox.NativeFoxResidency;
import com.maidweapon.port.fox.challenge.BlackFoxBossEntity;
import com.maidweapon.port.mastery.NativeCombatCredits;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import java.util.WeakHashMap;

/** Original SE formula, flat strength supplement before armor and target-scoped 1% bonus.
 * Only an authorized native Black Fox hit from the original white shrine blade qualifies.
 * No second hurt, permanent attributes, NBT writes or invulnerability bypass.
 */
public final class NativePurifyingEdge {
    private record Sample(long tick,double strength){}
    private static final WeakHashMap<ServerPlayer,Sample> STRENGTH=new WeakHashMap<>();
    private static final WeakHashMap<LivingEntity,Long> LAST=new WeakHashMap<>();
    public static double strength(double base,int refine,int kills){
        double value=base*(2-1/(1+(kills>=1000?.1:.05)*Math.max(0,refine)));
        return Double.isFinite(value)?Math.max(0,value):0;
    }
    private static NativeCombatCredits.Attack eligible(DamageSource source,LivingEntity target,float damage){
        if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()||!(target instanceof BlackFoxBossEntity boss)||target.level().isClientSide||!target.isAlive()
                ||!Float.isFinite(damage)||damage<=0) return null;
        var attack=NativeCombatCredits.resolveNativeBladeHit(source);
        if(attack==null||!boss.acceptsPurifyingEdge(source,attack.owner())) return null;
        var p=attack.owner();
        var stack=attack.carrier();
        // The SE predates awakening, but only an original home with stored or lawful oath residency can use it.
        if(!NativeShrineOffering.originalHome(p,stack)
                ||NativeFoxResidency.authorized(p,stack,NativeShrineOffering.WHITE_ID)==null) return null;
        if(!NativeSlashBladeSupport.hasPurifyingEdge(stack)){
            // Upgrade an already authorized shrine blade, never an arbitrary named blade.
            NativeSlashBladeSupport.ensurePurifyingEdge(stack);p.getInventory().setChanged();
        }
        return NativeSlashBladeSupport.hasPurifyingEdge(stack)&&NativeSlashBladeSupport.strength(stack)>0?attack:null;
    }
    static double strongest(ServerPlayer p){
        long now=p.getServer().overworld().getGameTime();var sample=STRENGTH.get(p);
        if(sample!=null&&now>=sample.tick&&now-sample.tick<20)return sample.strength;
        double best=0;
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            ItemStack candidate=p.getInventory().getItem(i);
            if(!NativeShrineOffering.isHomeCarrier(candidate))best=Math.max(best,NativeSlashBladeSupport.strength(candidate));
        }
        STRENGTH.put(p,new Sample(now,best));return best;
    }
    public static void incoming(LivingIncomingDamageEvent e){
        if(e.isCanceled())return;var attack=eligible(e.getSource(),e.getEntity(),e.getAmount());
        if(attack==null)return;
        double amount=e.getAmount()+Math.max(0,strongest(attack.owner())-NativeSlashBladeSupport.strength(attack.carrier()));
        if(Double.isFinite(amount))e.setAmount((float)Math.min(Float.MAX_VALUE,amount));
    }
    public static void beforeHealth(LivingDamageEvent.Pre e){
        var target=e.getEntity();var attack=eligible(e.getSource(),target,e.getNewDamage());
        if(attack==null)return;long now=attack.owner().getServer().overworld().getGameTime();
        // Absorption is handled after Pre. A wholly absorbed hit earns no bonus.
        if(e.getNewDamage()<=target.getAbsorptionAmount())return;
        Long last=LAST.get(target);if(last!=null&&now>=last&&now-last<20)return;
        float amount=e.getNewDamage()+target.getMaxHealth()*.01f;
        if(Float.isFinite(amount)&&amount>e.getNewDamage()){e.setNewDamage(amount);LAST.put(target,now);}
    }
    public static void stop(ServerStoppedEvent e){STRENGTH.clear();LAST.clear();}
    private NativePurifyingEdge(){}
}
