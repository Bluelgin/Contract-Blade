package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.capability.inputstate.CapabilityInputState;
import mods.flammpfeil.slashblade.util.InputCommand;
import mods.flammpfeil.slashblade.util.TargetSelector;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Disposable optional-runtime fixture. The zombie is ONLY an API test body, never a gameplay Boss. */
public final class NativeBlackComboVerification {
    public static void run(MinecraftServer server){
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("maid_weapon:fox_challenge")));
        require(level!=null,"arena");
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BlackComboFixture"));
        var origin=FoxChallengeArena.origin(FoxChallengeSavedData.get(server).cell(p.getUUID()));
        // Only this small area is needed for an API fixture; no second full arena generation.
        level.getChunkAt(origin);
        p.moveTo(origin.getX()+.5,origin.getY()+1,origin.getZ()+.5,0,0);
        p.setOnGround(true);
        var actor=new Zombie(level);actor.moveTo(p.getX(),p.getY(),p.getZ()+2,180,0);
        var foreign=new Zombie(level);foreign.moveTo(p.getX()+1,p.getY(),p.getZ()+2,0,0);
        var blade=NativeSlashBladeSupport.newBlack(level.registryAccess());
        require(!blade.isEmpty(),"registered named black blade");
        actor.setItemSlot(EquipmentSlot.MAINHAND,blade);
        require(level.addFreshEntity(actor)&&level.addFreshEntity(foreign),"actual fixture entities");
        try(var scope=NativeBlackCombatScope.open(actor,p,origin);var combo=new NativeBlackCombo(scope,actor.getMainHandItem())){
            combo.start(()->scope.beginCombo(source->false));
            var state=BladeStateAccess.of(actor.getMainHandItem()).orElseThrow();
            require(state.getComboSeq().getPath().equals("combo_b1"),"native B1 state");
            var bounds=new AABB(p.position().subtract(4,2,4),p.position().add(4,4,4));
            require(TargetSelector.getTargettableEntitiesWithinAABB(level,actor,bounds,6).equals(java.util.List.of(p)),"actual native selector did not isolate challenger");
            require(TargetSelector.getTargettableEntitiesWithinAABB(level,actor,bounds,1).isEmpty(),"native reach");
            require(NativeBlackCombatScope.targets(foreign,bounds,6)==null,"unrelated attack changed");
            // Controlled native clock: execute the original registry callback at its authored B1 tick 6.
            state.setLastActionTime(level.getGameTime()-6);
            combo.tick();
            require(scope.shots()>0,"B1 callback did not publish native projectiles");
            int shots=scope.shots();combo.tick();require(scope.shots()==shots,"duplicate same-tick execution");
            var denied=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(foreign,
                new net.neoforged.neoforge.common.damagesource.DamageContainer(actor.damageSources().mobAttack(actor),5));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(denied);
            require(denied.isCanceled(),"foreign damage accepted");
            var guardBlade=NativeSlashBladeSupport.newWhite(level.registryAccess());
            guardBlade.enchant(level.registryAccess().holderOrThrow(Enchantments.THORNS),1);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,guardBlade);
            var input=p.getData(CapabilityInputState.INPUT_STATE.get());
            input.getCommands().clear();input.getCommands().add(InputCommand.SNEAK);
            input.getLastPressTimes().put(InputCommand.SNEAK,level.getGameTime());
            require(NativeBlackGuard.defend(scope,actor)==NativeBlackGuard.Result.JUST,"actual Just Guard branch not observed");
            combo.stop();
            require(scope.shots()==0&&state.getComboSeq().getPath().equals("standby"),"native cleanup");
            require(TargetSelector.getTargettableEntitiesWithinAABB(level,actor,bounds,6).isEmpty(),"closed combo leaked target");
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_COMBO_PASS: actual named blade, registered B1 callback and spawned slashes, scoped target selector, foreign damage denied, native Just Guard and cleanup");
        }finally{actor.discard();foreign.discard();p.getInventory().clearContent();}
    }
    private static void require(boolean ok,String reason){if(!ok)throw new IllegalStateException("Black native combo fixture: "+reason);}
    private NativeBlackComboVerification(){}
}
