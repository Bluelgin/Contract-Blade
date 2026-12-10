package com.maidweapon.port.oath;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.interior.NativeInteriorService;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.config.OathConfig;
import com.maidweapon.port.domain.oath.OathRules;
import com.maidweapon.port.fox.challenge.NativeBlackCombatScope;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.mastery.NativeCombatCredits;
import com.maidweapon.port.domain.resonance.ResonanceRules;
import com.maidweapon.port.domain.resonance.ResonanceRules.Payment;
import com.maidweapon.port.network.PortStatusNetwork;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Actual probe oath lifecycle. No persistent session can grant buffs after a restart.
 * The native journal still governs recovery of any interrupted live maid.
 */
public final class NativeOathService {
    private record Session(ContractReference ref,EntityMaid maid,OathCooperation cooperation){}
    private record Actor(ServerPlayer owner,EntityMaid maid){
        boolean isMaid(){return maid!=null;}
    }
    private static final Map<ServerPlayer,Session> ACTIVE=new WeakHashMap<>();
    private static boolean ring(EntityMaid maid){
        return com.maidweapon.port.tlm.NativeBaubleCapabilities.live(maid)==com.maidweapon.port.tlm.NativeBaubleCapabilities.Ultimate.OATH;
    }
    private static ItemStack carrier(ServerPlayer p,Session session){
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);
            if(session.ref().equals(NativeChannelService.displayReference(stack))
                &&NativeChannelService.selectedLive(p.getServer(),p.getUUID(),stack)==session.maid())return stack;
        }
        return ItemStack.EMPTY;
    }
    private static boolean valid(ServerPlayer p,Session s){
        return p.isAlive()&&!p.isSpectator()&&s.maid().level()==p.level()&&!s.maid().isRemoved()
            &&s.maid().isAlive()&&ring(s.maid())&&!carrier(p,s).isEmpty()
            &&NativeResonanceService.currentLive(p.getServer(),p.getUUID(),s.maid())>0;
    }
    public static boolean burning(MinecraftServer server,UUID owner,UUID maid,UUID binding){
        if(server==null||!server.isSameThread())return false;
        var p=server.getPlayerList().getPlayer(owner);var s=p==null?null:ACTIVE.get(p);
        return s!=null&&s.ref().maid().equals(maid)&&s.ref().binding().equals(binding);
    }
    private static ServerPlayer owner(EntityMaid maid){
        var server=maid.getServer();var owner=maid.getOwnerUUID();
        if(server==null||owner==null)return null;
        return maid.level().getPlayerByUUID(owner) instanceof ServerPlayer local
            ? local : server.getPlayerList().getPlayer(owner);
    }
    private static Session activeSession(ServerPlayer owner,EntityMaid maid){
        if(owner==null)return null;
        var s=ACTIVE.get(owner);
        return s!=null&&(maid==null||s.maid()==maid)&&valid(owner,s)?s:null;
    }
    public static boolean active(ServerPlayer p){
        var s=ACTIVE.get(p);return s!=null&&valid(p,s);
    }
    /** Presentation snapshot only; never grants gameplay permissions. */
    public static int visualBalance(ServerPlayer p){
        var s=ACTIVE.get(p);
        if(s==null||p.getServer()==null||s.maid().level()!=p.level())return -1;
        return NativeResonanceService.currentLive(p.getServer(),p.getUUID(),s.maid());
    }
    private static void publishVisual(ServerPlayer p,boolean burning,int current){
        try { PortStatusNetwork.publishOath(p,burning,current); }
        catch(RuntimeException ignored){ /* Presentation cannot interrupt the contract. */ }
    }
    /** Trusted input: either summon from the actual held blade or use the sole following maid. */
    public static boolean toggle(ServerPlayer p){
        if(p.getServer()==null||!p.getServer().isSameThread()||!p.isAlive()||p.isSpectator())return false;
        if(ACTIVE.containsKey(p)){end(p,false);return true;}
        if(p.containerMenu!=p.inventoryMenu||NativeInteriorService.inside(p)||NativeInteriorService.recovering(p))return false;
        var server=p.getServer();var held=p.getMainHandItem();
        try{
            var data=NativeOathData.get(server);
            var stored=NativeCarriers.formalWeapon(held)?NativeChannelService.selected(server,p.getUUID(),held):null;
            // A stored ring on the held blade represents a distinct companion, never a way to
            // activate a second coexistence while another selected contract is following.
            boolean summon=stored!=null&&com.maidweapon.port.tlm.NativeBaubleCapabilities.stored(server,stored)
                ==com.maidweapon.port.tlm.NativeBaubleCapabilities.Ultimate.OATH;
            ContractReference ref=summon?stored:null;
            EntityMaid live=null;
            for(int i=0;i<p.getInventory().getContainerSize();i++){
                var stack=p.getInventory().getItem(i);
                if(!NativeCarriers.formalWeapon(stack))continue;
                var follower=NativeChannelService.selectedLive(server,p.getUUID(),stack);
                if(follower==null||NativeCompanionService.resident(follower))continue;
                if(ref!=null)return false;
                ref=NativeChannelService.displayReference(stack);
                live=follower;
            }
            if(ref==null||data.resting(p.getUUID(),ref.maid()))return false;
            if(summon){
                if(NativeResonanceService.currentStored(server,p.getUUID(),held)<=0)return false;
                if(!held.has(com.maidweapon.port.init.PortDataTypes.CONTRACT_CHANNELS.get())
                    &&!NativeChannelService.convertExternal(server,p.getUUID(),held))return false;
                live=PortContractLifecycleTrial.manifest(p.serverLevel(),p.blockPosition().relative(p.getDirection()),p.getUUID(),held);
                if(live==null)return false;
                ref=NativeChannelService.displayReference(held);
            }
            if(ref==null||live==null||live.level()!=p.level()||!ring(live)
                    ||NativeResonanceService.currentLive(server,p.getUUID(),live)<=0)return false;
            ACTIVE.put(p,new Session(ref,live,new OathCooperation()));
            publishVisual(p,true,visualBalance(p));
            p.displayClientMessage(Component.translatable("maid_weapon.native.oath.started"),true);return true;
        }catch(Exception rejected){return false;}
    }
    public static void tick(PlayerTickEvent.Pre e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null)return;
        try{
            var data=NativeOathData.get(p.getServer());data.tick(p.getUUID());
            var s=ACTIVE.get(p);if(s==null)return;
            int current=NativeResonanceService.currentLive(p.getServer(),p.getUUID(),s.maid());
            if(current==0){end(p,true);return;}
            if(!valid(p,s)){end(p,false);return;}
            var step=OathRules.tick(com.maidweapon.port.config.NativeRules.resonance().maximum(),com.maidweapon.port.config.NativeRules.oath(com.maidweapon.port.config.OathConfig.BURN,OathRules.BURN),data.remainder(p.getUUID(),s.ref().maid()));
            if(step.cost()>0&&NativeResonanceService.burnLive(p.getServer(),p.getUUID(),s.maid(),
                Math.min(current,step.cost()),NativeResonanceService.newAttempt())!=Payment.PAID){end(p,false);return;}
            data.remainder(p.getUUID(),s.ref().maid(),step.remainder());
            if(NativeResonanceService.currentLive(p.getServer(),p.getUUID(),s.maid())==0)end(p,true);
        }catch(RuntimeException rejected){end(p,false);}
    }
    public static void end(ServerPlayer p,boolean exhausted){
        var s=ACTIVE.remove(p);if(s==null||p.getServer()==null)return;
        int visualBalance=NativeResonanceService.currentLive(p.getServer(),p.getUUID(),s.maid());
        publishVisual(p,false,Math.max(0,visualBalance));
        try{
            if(exhausted&&p.isAlive())NativeOathData.get(p.getServer()).exhaust(p.getUUID(),s.ref().maid());
            var stack=carrier(p,s);
            if(!stack.isEmpty()&&s.maid().level() instanceof ServerLevel level)
                PortContractLifecycleTrial.capture(level,s.maid(),p.getUUID(),p.getScoreboardName(),stack);
            p.displayClientMessage(Component.translatable(exhausted?"maid_weapon.native.oath.exhausted":"maid_weapon.native.oath.ended"),true);
        }catch(RuntimeException failure){com.mojang.logging.LogUtils.getLogger().warn("Oath safe end failed",failure);}
    }
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)end(p,false);}
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)end(p,false);}
    public static void death(LivingDeathEvent e){
        if(!e.isCanceled()&&e.getEntity() instanceof ServerPlayer p){
            end(p,false);try{NativeOathData.get(p.getServer()).clearRest(p.getUUID());}catch(RuntimeException ignored){}
        }
    }
    public static void stop(ServerStoppingEvent e){for(var p:e.getServer().getPlayerList().getPlayers())end(p,false);}
    private static Actor actor(DamageSource source,LivingEntity target){
        Entity caused=source.getEntity(), direct=source.getDirectEntity();
        // SlashBlade area hits may set both DamageSource arguments to the owner.
        // A scoped proxy is never accepted as a fresh direct swing without launch proof.
        if(NativeSlashBladeSupport.loaded()&&NativeBlackCombatScope.currentProjectile()!=null){
            var hit=NativeCombatCredits.resolveHit(source);
            if(hit==null)return null;
            caused=caused instanceof EntityMaid?caused:hit.owner();
        }else if(direct instanceof Projectile shot){
            if(shot.level()!=target.level()||shot.getOwner()==null||shot.getOwner()!=caused)return null;
        }else if(caused!=direct){
            var hit=NativeCombatCredits.resolveHit(source);
            if(hit==null)return null;
            caused=hit.owner();
        }
        if(caused==null||caused.level()!=target.level())return null;
        EntityMaid maid=caused instanceof EntityMaid m?m:null;
        ServerPlayer player=caused instanceof ServerPlayer p?p:maid==null?null:owner(maid);
        if(player==null||player.level()!=target.level()||player.getServer()==null
                ||!player.getServer().isSameThread()||!player.isAlive()||player.isSpectator())return null;
        return new Actor(player,maid);
    }

    private static boolean nativeTarget(LivingEntity target){
        return BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace().equals("minecraft");
    }
    private static boolean cooperationTarget(Actor actor,LivingEntity target){
        return nativeTarget(target)&&target instanceof Enemy&&!target.isAlliedTo(actor.owner());
    }
    /** Only real, positive damage can set up the opposite attacker's same-target bonus. */
    public static void damaged(LivingDamageEvent.Post e){
        var target=e.getEntity();
        if(target.level().isClientSide||!(e.getNewDamage()>0)||!Float.isFinite(e.getNewDamage())
                ||!nativeTarget(target)||!(target instanceof Enemy))return;
        try{
            var actor=actor(e.getSource(),target);
            if(actor==null||!cooperationTarget(actor,target))return;
            var s=activeSession(actor.owner(),actor.maid());
            if(s!=null)s.cooperation().record(target,actor.isMaid(),target.level().getGameTime());
        }catch(RuntimeException rejected){ /* Unreadable authority cannot create hit proof. */ }
    }

    public static void damage(LivingIncomingDamageEvent e){
        var target=e.getEntity();
        if(target.level().isClientSide||e.isCanceled()||!(e.getAmount()>0)||!Float.isFinite(e.getAmount()))return;
        try{
            if(target instanceof EntityMaid maid&&activeSession(owner(maid),maid)!=null){
                e.setCanceled(true);return;
            }
            double multiplier=1;
            var actor=actor(e.getSource(),target);
            if(actor!=null){
                var s=activeSession(actor.owner(),actor.maid());
                if(s!=null&&nativeTarget(target)){
                    multiplier*=1+(actor.isMaid()?NativeRules.oath(OathConfig.MAID_DAMAGE,OathRules.MAID_DAMAGE)
                        :NativeRules.oath(OathConfig.PLAYER_DAMAGE,OathRules.PLAYER_DAMAGE));
                    double bonus=NativeRules.oath(OathConfig.COOP_DAMAGE,.15);
                    int interval=OathConfig.SPEC.isLoaded()?OathConfig.COOP_INTERVAL.get():20;
                    if(bonus>0&&cooperationTarget(actor,target)&&s.cooperation().boosted(
                            target,actor.isMaid(),target.level().getGameTime(),interval))
                        multiplier*=1+bonus;
                }
                if(!actor.isMaid()){
                    var p=actor.owner();
                    multiplier*=1-Math.min(.5,NativeOathData.get(p.getServer()).penalty(p.getUUID())
                        *NativeRules.oath(OathConfig.BACKLASH_OUT,OathRules.BACKLASH_OUT));
                }
            }
            if(target instanceof ServerPlayer p){
                if(active(p))multiplier*=1-NativeRules.oath(OathConfig.PLAYER_DEFENSE,OathRules.PLAYER_DEFENSE);
                multiplier*=1+Math.min(.5,NativeOathData.get(p.getServer()).penalty(p.getUUID())
                    *NativeRules.oath(OathConfig.BACKLASH_IN,OathRules.BACKLASH_IN));
            }
            // Unknown mod target caps are not safe to amplify.
            if(multiplier>1&&!nativeTarget(target))multiplier=1;
            e.setAmount((float)Math.min(Float.MAX_VALUE,e.getAmount()*multiplier));
        }catch(RuntimeException rejected){ /* Unknown data must not grant an effect. */ }
    }
    private NativeOathService(){}
}
