package com.maidweapon.port.fox.shrine;

import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import java.util.WeakHashMap;

/** Original SE formula, flat strength supplement before armor and target-scoped 1% bonus.
 * Direct native player melee only until source-blade provenance for SlashArts is verified.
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
    private static ServerPlayer eligible(DamageSource source,LivingEntity target,float damage){
        if(target.level().isClientSide||!target.isAlive()||!Float.isFinite(damage)||damage<=0
            ||!(source.getEntity() instanceof ServerPlayer p)||source.getDirectEntity()!=p||!source.is(DamageTypes.PLAYER_ATTACK)
            ||p==target||!p.isAlive()||p.isSpectator()||p.level()!=target.level())return null;
        var stack=p.getMainHandItem();
        if(!NativeSlashBladeSupport.hasPurifyingEdge(stack)){
            // Upgrade already acquired native shrine blades, not arbitrary named blade copies.
            if(!NativeShrineOffering.originalHome(p,stack)||ContractAbilityProgressionService.query(p,stack,WhiteFoxBlessingGrowth.ID).status()!=ContractAbilityProgressionService.Status.READY)return null;
            NativeSlashBladeSupport.ensurePurifyingEdge(stack);p.getInventory().setChanged();
        }
        return NativeSlashBladeSupport.hasPurifyingEdge(stack)&&NativeSlashBladeSupport.strength(stack)>0
            &&ContractAbilityProgressionService.query(p,stack,WhiteFoxBlessingGrowth.ID).status()==ContractAbilityProgressionService.Status.READY?p:null;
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
        if(e.isCanceled())return;var p=eligible(e.getSource(),e.getEntity(),e.getAmount());
        if(p==null)return;
        double amount=e.getAmount()+Math.max(0,strongest(p)-NativeSlashBladeSupport.strength(p.getMainHandItem()));
        if(Double.isFinite(amount))e.setAmount((float)Math.min(Float.MAX_VALUE,amount));
    }
    public static void beforeHealth(LivingDamageEvent.Pre e){
        var target=e.getEntity();var p=eligible(e.getSource(),target,e.getNewDamage());
        if(p==null)return;long now=p.getServer().overworld().getGameTime();
        // Absorption is handled after Pre. A wholly absorbed hit earns no bonus.
        if(e.getNewDamage()<=target.getAbsorptionAmount())return;
        Long last=LAST.get(target);if(last!=null&&now>=last&&now-last<20)return;
        float amount=e.getNewDamage()+target.getMaxHealth()*.01f;
        if(Float.isFinite(amount)&&amount>e.getNewDamage()){e.setNewDamage(amount);LAST.put(target,now);}
    }
    public static void stop(ServerStoppedEvent e){STRENGTH.clear();LAST.clear();}
    private NativePurifyingEdge(){}
}
