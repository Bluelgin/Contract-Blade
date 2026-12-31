package com.maidweapon.port.fox;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.ability.progression.*;
import com.maidweapon.port.domain.resonance.ResonanceRules;
import com.maidweapon.port.domain.resonance.SpiritCosts;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.mastery.NativeCombatCredits;
import com.maidweapon.port.fox.challenge.NativeBlackFoxSwordArt;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import net.minecraft.world.damagesource.DamageSource;
import com.maidweapon.port.tlm.NativeBaubleCapabilities;
import com.maidweapon.port.oath.NativeOathService;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import static com.maidweapon.port.fox.WhiteFoxGuardRuntime.Action.*;

/** White fox support mechanics for the authorized shrine home or isolated DEV origin.
 * The ability query checks the original home and durable Black Fox victory; validated hits drive the paired route.
 */
public final class NativeWhiteFoxService {
    private static final ResourceLocation HEALTH=ResourceLocation.parse("maid_weapon:white_fox_health");
    private static final ResourceLocation SPEED=ResourceLocation.parse("maid_weapon:white_fox_attack_speed");
    private static final ResourceLocation MOVE=ResourceLocation.fromNamespaceAndPath("maid_weapon_port_probe","white_guard");
    private static final Map<ServerPlayer,WhiteFoxGuardRuntime> RUNTIME=new WeakHashMap<>();
    private record Shield(MobEffectInstance effect,int duration){}
    /** Each Pre/Post pair owns exactly its own next-hit shield; nested damage cannot claim its parent's grant. */
    private static final class HitFrame {
        final DamageSource source;
        long oathTicks;
        HitFrame(DamageSource source){this.source=source;}
    }
    private static final Map<ServerPlayer,Deque<HitFrame>> FRAMES=new WeakHashMap<>();
    private static HitFrame enter(ServerPlayer player,DamageSource source){
        var frame=new HitFrame(source);
        FRAMES.computeIfAbsent(player,k->new ArrayDeque<>()).push(frame);
        return frame;
    }
    private static void settleShield(ServerPlayer player,DamageSource source){
        var stack=FRAMES.get(player);
        if(stack==null||stack.isEmpty()||stack.peek().source!=source)return;
        var frame=stack.pop();
        if(stack.isEmpty())FRAMES.remove(player);
        if(frame.oathTicks>0 && player.isAlive()){
            clearShield(player);shield(player,frame.oathTicks);
        }
    }
    private static final Map<ServerPlayer,Shield> SHIELDS=new WeakHashMap<>();
    private static final Map<ServerPlayer,Map<Holder<MobEffect>,MobEffectInstance>> PASSIVE=new WeakHashMap<>();
    private static final List<Holder<MobEffect>> DISPEL=List.of(MobEffects.POISON,MobEffects.WITHER,
        MobEffects.MOVEMENT_SLOWDOWN,MobEffects.WEAKNESS,MobEffects.BLINDNESS,MobEffects.CONFUSION,
        MobEffects.DIG_SLOWDOWN,MobEffects.HUNGER);
    private record Context(ItemStack carrier,WhiteFoxBlessingGrowth.Profile profile){}
    private static Context hand(ServerPlayer p,ItemStack stack){
        var result=ContractAbilityProgressionService.query(p,stack,WhiteFoxBlessingGrowth.ID);
        return result.status()==ContractAbilityProgressionService.Status.READY
            ?new Context(stack,new WhiteFoxBlessingGrowth.Profile(result.capabilities())):null;
    }
    private static Context context(ServerPlayer p){
        var main=hand(p,p.getMainHandItem());return main!=null?main:hand(p,p.getOffhandItem());
    }
    private static long now(ServerPlayer p){return p.getServer().overworld().getGameTime();}
    private static WhiteFoxGuardRuntime state(ServerPlayer p){return RUNTIME.computeIfAbsent(p,k->new WhiteFoxGuardRuntime());}
    private static int cost(SpiritCosts.Action action){return SpiritCosts.scaledPoints(com.maidweapon.port.config.NativeRules.resonance().maximum(),action.basisPoints);}
    private static boolean affordable(ServerPlayer p,Context c,SpiritCosts.Action action){
        var server=p.getServer();var ref=NativeChannelService.selected(server,p.getUUID(),c.carrier());
        if(ref!=null)return NativeBaubleCapabilities.stored(server,ref)==NativeBaubleCapabilities.Ultimate.ENDLESS
            ||NativeResonanceService.currentStored(server,p.getUUID(),c.carrier())>=cost(action);
        var live=NativeChannelService.selectedLive(server,p.getUUID(),c.carrier());
        return live!=null&&NativeOathService.active(p);
    }
    private static boolean charge(ServerPlayer p,Context c,SpiritCosts.Action action){
        if(hand(p,c.carrier())==null)return false;
        var server=p.getServer();var attempt=NativeResonanceService.newAttempt();
        var live=NativeChannelService.selectedLive(server,p.getUUID(),c.carrier());
        var paid=live==null?NativeResonanceService.payStored(server,p.getUUID(),c.carrier(),cost(action),attempt)
            :NativeResonanceService.payLive(server,p.getUUID(),live,cost(action),attempt);
        return paid==ResonanceRules.Payment.PAID||paid==ResonanceRules.Payment.WAIVED;
    }
    private static void cue(LivingEntity e){
        if(e.level() instanceof net.minecraft.server.level.ServerLevel level)
            level.sendParticles(ParticleTypes.END_ROD,e.getX(),e.getY()+1,e.getZ(),8,.4,.5,.4,.03);
    }
    private static boolean cleanse(LivingEntity e){
        for(var effect:DISPEL)if(e.hasEffect(effect))return e.removeEffect(effect);return false;
    }
    private static boolean needsCleanse(LivingEntity e){return DISPEL.stream().anyMatch(e::hasEffect);}
    private static void movement(ServerPlayer p,double amount){
        var a=p.getAttribute(Attributes.MOVEMENT_SPEED);if(a==null)return;
        var old=a.getModifier(MOVE);if(old!=null&&old.amount()==amount)return;
        if(old!=null)a.removeModifier(MOVE);
        if(amount>0)a.addTransientModifier(new AttributeModifier(MOVE,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    private static void clearShield(ServerPlayer p){
        var s=SHIELDS.remove(p);if(s!=null&&p.getEffect(MobEffects.ABSORPTION)==s.effect()
            &&s.effect().getAmplifier()==0&&s.effect().getDuration()<=s.duration())p.removeEffect(MobEffects.ABSORPTION);
    }
    private static void shield(ServerPlayer p,long ticks){
        if(p.hasEffect(MobEffects.ABSORPTION))return;
        int duration=(int)ticks;if(p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,duration,0)))
            SHIELDS.put(p,new Shield(p.getEffect(MobEffects.ABSORPTION),duration));
    }
    private static void passive(ServerPlayer p,Holder<MobEffect> effect,boolean enabled){
        var own=PASSIVE.computeIfAbsent(p,k->new HashMap<>());var applied=own.get(effect);var active=p.getEffect(effect);
        boolean ours=active!=null&&active==applied&&active.getAmplifier()==0&&active.getDuration()<=120;
        if(!enabled){if(ours)p.removeEffect(effect);own.remove(effect);if(own.isEmpty())PASSIVE.remove(p);return;}
        if(active!=null&&!ours){own.remove(effect);return;}
        if(active!=null&&active.getDuration()>60)return;
        p.addEffect(new MobEffectInstance(effect,120,0,true,false,true));
        var granted=p.getEffect(effect);if(granted!=null&&granted.getAmplifier()==0)own.put(effect,granted);
    }
    private static void refresh(ServerPlayer p,Context c){
        double health = c == null ? 0 : c.profile().number("health_bonus");
        double speed = c == null ? 0 : c.profile().number("attack_speed_bonus");
        NativeFoxAttributes.apply(p, Attributes.MAX_HEALTH, HEALTH, Math.max(0, Math.min(.5,health)));
        NativeFoxAttributes.apply(p, Attributes.ATTACK_SPEED, SPEED, Math.max(0, Math.min(.3,speed)));
        if(p.getHealth()>p.getMaxHealth())p.setHealth(p.getMaxHealth());
        if(c==null){
            passive(p,MobEffects.MOVEMENT_SPEED,false);passive(p,MobEffects.REGENERATION,false);
            passive(p,MobEffects.DAMAGE_RESISTANCE,false);clearShield(p);movement(p,0);
            var state=RUNTIME.get(p);if(state!=null)state.suspend();return;
        }
        var f=c.profile();
        passive(p,MobEffects.MOVEMENT_SPEED,f.has("blessing_heal"));
        passive(p,MobEffects.REGENERATION,f.has("blessing_lantern"));
        passive(p,MobEffects.DAMAGE_RESISTANCE,f.has("blessing_crisis"));
        movement(p,f.has("blessing_mobility")&&state(p).moving(now(p))?f.number("move_speed"):0);
    }
    private static void crisis(ServerPlayer p,Context c,float health){
        var f=c.profile();
        if(!f.has("blessing_crisis")||health<=0||health>p.getMaxHealth()*f.number("crisis_threshold"))return;
        if(!affordable(p,c,SpiritCosts.Action.WHITE_CRISIS)
            ||!WhiteFoxBlessingCooldownData.get(p.getServer()).consumeCrisis(p.getUUID(),now(p),f.ticks("crisis_cooldown"))
            ||!charge(p,c,SpiritCosts.Action.WHITE_CRISIS))return;
        shield(p,f.ticks("crisis_shield_ticks"));cleanse(p);cue(p);
    }
    public static void tick(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null)return;
        var c=context(p);
        if(c==null&&!RUNTIME.containsKey(p)&&!PASSIVE.containsKey(p)
                &&!NativeFoxAttributes.present(p,Attributes.MAX_HEALTH,HEALTH)
                &&!NativeFoxAttributes.present(p,Attributes.ATTACK_SPEED,SPEED))return;
        refresh(p,c);if(c==null||!p.isAlive())return;
        var f=c.profile();
        if(f.has("blessing_cleanse")&&needsCleanse(p)&&affordable(p,c,SpiritCosts.Action.WHITE_CLEANSE)
            &&state(p).consume(CLEANSE,now(p),f.ticks("cleanse_cooldown"))
            &&charge(p,c,SpiritCosts.Action.WHITE_CLEANSE)&&cleanse(p))cue(p);
        crisis(p,c,p.getHealth());
    }
    private record Strike(ServerPlayer owner,Context blessing,WhiteFoxGuardRuntime.HitMode mode){}
    private static Strike strike(LivingEntity target,DamageSource source){
        var attack=NativeCombatCredits.resolveHit(source);
        if(attack==null)return null;
        var p=attack.owner();
        if(p==target||!p.isAlive()||p.isSpectator()||p.level()!=target.level()||p.isAlliedTo(target)
            ||target.isAlliedTo(p)||target instanceof TamableAnimal t&&p.getUUID().equals(t.getOwnerUUID()))return null;
        var main=p.getMainHandItem();
        var current=NativeChannelService.displayReference(main);
        if(current==null||!current.equals(attack.ref()))return null;
        var white=hand(p,main);
        if(white!=null)return new Strike(p,white,WhiteFoxGuardRuntime.HitMode.WHITE);
        var off=hand(p,p.getOffhandItem());
        if(off==null||!off.profile().has("blessing_resonance")||!NativeSlashBladeSupport.loaded()
            ||NativeBlackFoxSwordArt.resident(p,main)==null)return null;
        return new Strike(p,off,WhiteFoxGuardRuntime.HitMode.RESONANCE);
    }
    public static void beforeDamage(LivingDamageEvent.Pre e){
        if(e.getEntity().level().isClientSide)return;
        var p=e.getEntity() instanceof ServerPlayer player?player:null;
        var c=p!=null&&p.isAlive()&&!e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)?context(p):null;
        // Track even a nested, unqualified hit if an outer hit is waiting on this player.
        var frame=p!=null&&(c!=null||FRAMES.containsKey(p))?enter(p,e.getSource()):null;
        if(!(e.getNewDamage()>0)||!Float.isFinite(e.getNewDamage()))return;
        var hit=strike(e.getEntity(),e.getSource());
        if(hit!=null&&hit.blessing.profile().has("blessing_edge")
            &&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType()).getNamespace().equals("minecraft")){
            // As on Forge, an absorbed hit must not use the edge's cooldown or bypass the old shield.
            var f=hit.blessing.profile();
            e.getContainer().addModifier(net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.ABSORPTION,
                (container,absorption)->{
                    float old=container.getNewDamage();
                    if(Float.isFinite(absorption)&&absorption>=0&&old>absorption
                        &&state(hit.owner).consume(EDGE,now(hit.owner),f.ticks("edge_cooldown"))){
                        var key=hit.mode==WhiteFoxGuardRuntime.HitMode.WHITE?"edge_damage":"resonance_damage";
                        container.setNewDamage((float)Math.min(Float.MAX_VALUE,old+f.number(key)));cue(hit.owner);
                    }
                    return absorption;
                });
        }
        if(c==null)return;
        e.getContainer().addModifier(net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.ABSORPTION,
            (container, absorption)->WhiteFoxDamageBoundary.afterAbsorption(container,absorption,
                damage->defend(p,c,(float)damage,frame)));
    }
    private static float defend(ServerPlayer p,Context c,float amount,HitFrame frame){
        var f=c.profile();var state=state(p);
        if(f.has("blessing_guard")&&state.consume(GUARD,now(p),f.ticks("guard_cooldown"))){
            amount=f.guardedDamage(amount);cue(p);
            if(f.has("blessing_mobility"))state.move(now(p),f.ticks("move_ticks"));
            if(f.has("blessing_lantern"))shield(p,f.ticks("guard_shield_ticks"));refresh(p,c);
        }
        if(f.has("blessing_oath")&&state.protectedNow(now(p)))amount*=1-(float)f.number("protection_reduction");
        if(amount>=p.getHealth()){
            if(!f.has("blessing_oath")||p.getMainHandItem().is(Items.TOTEM_OF_UNDYING)||p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                ||!WhiteFoxBlessingCooldownData.get(p.getServer()).consume(p.getUUID(),now(p),f.ticks("oath_cooldown")))return amount;
            amount=Math.max(0,p.getHealth()-1);
            if(charge(p,c,SpiritCosts.Action.WHITE_OATH)){
                // Applying now would charge the old absorption debit against the just-created, capped shield.
                cleanse(p);frame.oathTicks=f.ticks("oath_shield_ticks");state.protect(now(p),f.ticks("protection_ticks"));
            }
            p.getServer().overworld().getDataStorage().save();cue(p);
            p.displayClientMessage(Component.translatable("maid_weapon.native.white.rescue"),true);
        }else crisis(p,c,p.getHealth()-amount);
        return amount;
    }
    public static void afterDamage(LivingDamageEvent.Post e){
        if(e.getEntity().level().isClientSide)return;
        if(e.getEntity() instanceof ServerPlayer defender)settleShield(defender,e.getSource());
        if(!(e.getNewDamage()>0)||!Float.isFinite(e.getNewDamage()))return;
        var hit=strike(e.getEntity(),e.getSource());if(hit==null)return;
        var p=hit.owner();var c=hit.blessing();var f=c.profile();
        if(f.has("blessing_heal")&&state(p).hit(now(p),(int)f.number("heal_hits"),f.ticks("heal_interval"),p.getHealth()<p.getMaxHealth())
            &&charge(p,c,SpiritCosts.Action.WHITE_HEAL)){
            p.heal((float)f.number("heal_amount"));cue(p);
            if(f.has("blessing_domain"))p.level().getEntitiesOfClass(EntityMaid.class,p.getBoundingBox().inflate(f.number("ally_radius")),
                m->m.isAlive()&&p.getUUID().equals(m.getOwnerUUID())&&m.getHealth()<m.getMaxHealth()
                    &&m.distanceToSqr(p)<=f.number("ally_radius")*f.number("ally_radius")).stream()
                .min(Comparator.comparingDouble(m->m.distanceToSqr(p))).ifPresent(m->{
                    if(charge(p,c,SpiritCosts.Action.WHITE_MAID_HEAL)){m.heal((float)f.number("ally_heal"));cue(m);}
                });
        }
    }
    private static void cleanup(ServerPlayer p){refresh(p,null);RUNTIME.remove(p);FRAMES.remove(p);}
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)cleanup(p);}
    public static void death(LivingDeathEvent e){if(e.getEntity() instanceof ServerPlayer p&&!e.isCanceled())cleanup(p);}
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)cleanup(p);}
    public static void stop(ServerStoppingEvent e){
        for(var p:e.getServer().getPlayerList().getPlayers())cleanup(p);
    }
    private NativeWhiteFoxService(){}
}
