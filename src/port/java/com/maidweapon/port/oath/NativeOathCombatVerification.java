package com.maidweapon.port.oath;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.config.OathConfig;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Invoked only by the disposable native-gameplay fixture command. */
public final class NativeOathCombatVerification {
    public static void run(ServerLevel level)throws Exception{
        var pos=level.getSharedSpawnPos().above(26);
        level.getChunkAt(pos);
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"OathCombatFixture"));
        player.moveTo(pos,0,0);
        level.addNewPlayer(player);
        var cleanup=new ArrayList<Entity>();
        var maid=new EntityMaid(level);
        maid.setOwnerUUID(player.getUUID());
        maid.setOrderedToSit(false);
        maid.setHomeModeEnable(false);
        maid.getMaidBauble().setStackInSlot(0,NativeContent.OATH_RING.get().getDefaultInstance());
        maid.moveTo(pos,0,0);
        cleanup.add(maid);
        var blade=new ItemStack(NativeContent.SWORD.get());
        var server=level.getServer();
        try{
            check(level.addFreshEntity(maid),"publish fixture maid");
            check(PortContractLifecycleTrial.capture(level,maid,player.getUUID(),player.getScoreboardName(),blade)
                &&NativeChannelService.convertExternal(server,player.getUUID(),blade),"bind Oath companion");
            player.setItemInHand(InteractionHand.MAIN_HAND,blade);
            check(NativeOathService.toggle(player)&&NativeOathService.active(player),"actual Oath toggle, from stored blade");
            var live=NativeChannelService.selectedLive(server,player.getUUID(),blade);
            check(live!=null,"resolve manifested companion");
            cleanup.add(live);
            player.getInventory().setItem(1,blade);
            var bow=new ItemStack(Items.BOW);
            player.setItemInHand(InteractionHand.MAIN_HAND,bow);

            var target=zombie(level,player,cleanup);
            var second=zombie(level,player,cleanup);
            var shot=new Arrow(level,player,new ItemStack(Items.ARROW),bow);
            var trueArrow=player.damageSources().arrow(shot,player);
            var wrongArrow=player.damageSources().arrow(shot,live);
            var maidHit=live.damageSources().mobAttack(live);
            double playerScale=1+NativeRules.oath(OathConfig.PLAYER_DAMAGE,.20);
            double maidScale=1+NativeRules.oath(OathConfig.MAID_DAMAGE,.30);
            double cooperation=1+NativeRules.oath(OathConfig.COOP_DAMAGE,.15);

            hit(second,wrongArrow,1,"contradictory source/projectile owner gets no Oath");
            hit(second,maidHit,maidScale,"contradictory arrow did not establish opposite hit proof");
            hit(target,trueArrow,playerScale,"native arrow stays empowered with the true blade in inventory");
            hit(target,maidHit,maidScale*cooperation,"maid follows the player's arrow against the same enemy");
            hit(target,trueArrow,playerScale,"the paired attackers share the cooldown");
            hit(second,trueArrow,playerScale*cooperation,"player follows the maid against the other enemy");
            check(NativeOathService.toggle(player)&&!NativeOathService.active(player),"stop Oath while holding bow");
            hit(target,trueArrow,1,"Oath damage ends with the session");
            check(NativeChannelService.selected(server,player.getUUID(),blade)!=null,"ordinary return to blade");
            player.getInventory().setItem(1,ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.MAIN_HAND,blade);
            check(com.maidweapon.port.companion.NativeCompanionService.manifestRequested(player,blade),
                "ordinary manifestation before Oath while holding different item");
            var follower=NativeChannelService.selectedLive(server,player.getUUID(),blade);
            check(follower!=null,"resolve ordinary manifested companion");
            cleanup.add(follower);
            player.getInventory().setItem(1,blade);
            player.setItemInHand(InteractionHand.MAIN_HAND,bow);
            follower.setOrderedToSit(true);
            check(!NativeOathService.toggle(player),"resident cannot be pulled into Oath");
            follower.setOrderedToSit(false);
            check(NativeOathService.toggle(player)&&NativeOathService.active(player),
                "sole follower can start Oath without held carrier");
            hit(target,trueArrow,playerScale,"previous session cooperation cannot transfer");
            check(NativeOathService.toggle(player),"end follower Oath");

            LogUtils.getLogger().info("NATIVE_OATH_COMBAT_PASS: native ranged source, both cooperation directions, cooldown, provenance rejection and safe recall");
        }finally{
            NativeOathService.end(player,false);
            for(var entity:cleanup)if(!entity.isRemoved())entity.discard();
            player.getInventory().clearContent();
            level.removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
        }
    }
    private static Zombie zombie(ServerLevel level,ServerPlayer player,ArrayList<Entity> cleanup){
        var zombie=new Zombie(level);
        zombie.setNoAi(true);
        zombie.moveTo(player.blockPosition().offset(2+cleanup.size(),0,0),0,0);
        level.getChunkAt(zombie.blockPosition());
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        check(level.addFreshEntity(zombie),"publish normal hostile");
        cleanup.add(zombie);
        return zombie;
    }
    private static void hit(Zombie target,DamageSource source,double scale,String proof){
        target.invulnerableTime=0;
        float before=target.getHealth();
        check(target.hurt(source,2)&&Math.abs((before-target.getHealth())-2*scale)<.001,proof
            +" (expected "+(2*scale)+", got "+(before-target.getHealth())+")");
    }
    private static void check(boolean pass,String proof){
        if(!pass)throw new IllegalStateException("Oath combat fixture: "+proof);
    }
    private NativeOathCombatVerification(){}
}
