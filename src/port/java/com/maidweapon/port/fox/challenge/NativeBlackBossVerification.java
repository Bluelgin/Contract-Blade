package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Real registered Boss, original seal executor, real ranged entities and lethal/final-core transition. */
public final class NativeBlackBossVerification {
    public static void run(MinecraftServer server){
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("maid_weapon:fox_challenge")));
        require(level!=null,"challenge dimension");
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BlackBossFixture"));
        var foreign=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BlackBossForeign"));
        var origin=FoxChallengeArena.origin(FoxChallengeSavedData.get(server).cell(p.getUUID()));
        FoxChallengeArena.build(level,origin);
        var at=FoxChallengeArena.bossSpawn(origin);
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()-3.5,0,0);
        foreign.moveTo(p.getX()+1,p.getY(),p.getZ(),0,0);
        p.setItemInHand(InteractionHand.MAIN_HAND,NativeSlashBladeSupport.newWhite(level.registryAccess()));
        var boss=BlackFoxBossCompat.spawn(p,origin);
        require(boss!=null&&level.getEntity(boss.getUUID())==boss,"native boss publication");
        try{
            require(NativeSlashBladeSupport.isBlack(boss.getMainHandItem()),"original black blade");
            float hp=boss.getHealth();
            require(!boss.hurt(foreign.damageSources().playerAttack(foreign),20)&&boss.getHealth()==hp,"foreign damage");
            boss.combat().fight().start(BlackFoxFight.Skill.STAGGER);
            require(boss.hurt(p.damageSources().playerAttack(p),10)&&boss.getHealth()<hp,"real authorized boss hit");
            boss.combat().ranged().volley(p);
            require(boss.combat().ranged().formation().mask()!=0,"original native phantom formation");
            var bounds=new AABB(Vec3.atLowerCornerOf(origin.offset(-24,0,-24)),Vec3.atLowerCornerOf(origin.offset(25,19,25)));
            var shots=level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,bounds,e->e.getOwner()==boss);
            require(shots.size()>=3&&shots.stream().allMatch(boss.combat().ranged()::held),"actual held phantom swords");
            boss.combat().ranged().clear();
            require(shots.stream().allMatch(e->e.isRemoved()),"ranged cleanup");
            boss.setHealth(boss.getMaxHealth()*.49f);
            boss.combat().fight().start(BlackFoxFight.Skill.APPROACH);
            require(boss.combat().seals().begin(p),"original seal summon");
            for(int i=0;i<12;i++)boss.combat().fight().advance();
            boss.combat().seals().tick(p);
            var seals=level.getEntitiesOfClass(BlackFoxCoreEntity.class,bounds,BlackFoxCoreEntity::isSeal);
            require(seals.size()==4&&boss.combat().seals().remaining()==4,"four real seal objectives");
            require(!boss.hurt(p.damageSources().playerAttack(p),1000),"sealed boss damage");
            for(var core:seals){
                require(!core.hurt(foreign.damageSources().playerAttack(foreign),1000),"foreign seal damage");
                require(core.hurt(p.damageSources().playerAttack(p),1000),"real seal break");
            }
            require(!boss.combat().seals().active()&&seals.stream().allMatch(e->e.isRemoved()),"seal array cleared");
            boss.combat().fight().start(BlackFoxFight.Skill.STAGGER);
            boss.invulnerableTime=0;
            require(boss.hurt(p.damageSources().playerAttack(p),2000),"lethal boss hit");
            require(boss.getHealth()==1&&boss.combat().corruption().finalStand()&&boss.combat().fight().skill()==BlackFoxFight.Skill.DOOM,"lethal transition");
            var cores=level.getEntitiesOfClass(BlackFoxCoreEntity.class,bounds,e->!e.isSeal()&&!e.isRemoved());
            require(cores.size()==1,"one actual final core");
            require(!cores.getFirst().hurt(foreign.damageSources().playerAttack(foreign),2000),"foreign final core damage");
            require(cores.getFirst().hurt(p.damageSources().playerAttack(p),2000),"actual final core break");
            require(BlackFoxEncounters.defeated(boss)&&boss.combat().fight().skill()==BlackFoxFight.Skill.DEFEATED,"original defeat state");
            require(cores.getFirst().isRemoved(), "final core cleanup");
            // Advance the real DEFEATED controller branch through its full retirement window.
            int retirementTicks = boss.combat().fight().duration();
            for (int tick = 0; tick < retirementTicks; tick++) boss.combat().tick();
            require(boss.isRemoved() && level.getEntity(boss.getUUID()) == null
                    && BlackFoxEncounters.get(p) == null && !NativeBlackCombatScope.actor(boss)
                    && !BlackFoxEncounters.defeated(boss), "automatic encounter retirement and scope cleanup");
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_BOSS_PASS: registered real boss, authorized hits, native formation, four seal cores, lethal transition, final core break and automatic retirement; fixture only");
        } finally {
            if (!boss.isRemoved()) BlackFoxEncounters.retire(boss);
            p.getInventory().clearContent();
        }
        shadow(level,origin);
    }

    private static void shadow(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos origin) {
        var owner=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ShadowOwner"));
        var guest=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ShadowGuest"));
        var foreign=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ShadowForeign"));
        var center=Vec3.atBottomCenterOf(origin).add(0,1,0);
        owner.moveTo(center.x,center.y,center.z+6,0,0);
        guest.moveTo(center.x,center.y,center.z-6,0,0);
        foreign.moveTo(center.x+1,center.y,center.z+6,0,0);
        var fox=BlackFoxBossCompat.spawn(owner,origin);
        require(fox!=null,"register test shadow duel");
        try {
            fox.enableShadow();
            BlackFoxEncounters.addGuests(fox,java.util.List.of(guest));
            require(fox.getMainHandItem().isEmpty(),"shadow boss wields no sword");
            require(BlackFoxShadowFight.targets(fox,BlackFoxShadowPattern.MAW,center,0).equals(java.util.List.of(owner)),
                    "authoritative danger half includes the host but neither the safe guest nor the collocated outsider");
            require(BlackFoxShadowFight.targets(fox,BlackFoxShadowPattern.MAW,center,Math.PI).equals(java.util.List.of(guest)),
                    "authoritative opposite half includes the guest");
            var feet=fox.position();
            float ownerHealth=owner.getHealth(),guestHealth=guest.getHealth();
            fox.setHealth(fox.getMaxHealth()*.49f);
            fox.shadowFight().tick(owner);
            require(fox.shadowPattern()==BlackFoxShadowPattern.UNBOUND && fox.shadowUnbound(),
                    "real health transition enters the open domain");
            fox.setDeltaMovement(1,0,0);
            fox.shadowFight().tick(owner);
            require(Math.abs(fox.shadowCenter().x-feet.x)<.0001
                    && Math.abs(fox.shadowCenter().z-feet.z)<.0001
                    && feet.subtract(center).horizontalDistanceSqr()>.5
                    && fox.position().distanceToSqr(fox.shadowArenaCenter())<.0001 && fox.getDeltaMovement().lengthSqr()==0,
                    "the transition instantly snaps to center and preserves a separate departure anchor");
            fox.setDeltaMovement(1,.23,-1);
            fox.shadowFight().holdPossessed();
            var hover=Vec3.atBottomCenterOf(origin).add(0,1.02+BlackFoxPossessionBeat.HOVER,0);
            require(fox.position().distanceToSqr(hover)<.0001 && fox.getDeltaMovement().lengthSqr()==0,
                    "the possessed entity pins to a melee-height hover at the center");
            require(BlackFoxShadowFight.targets(fox,BlackFoxShadowPattern.UNBOUND,feet,0).isEmpty()
                    && owner.getHealth()==ownerHealth && guest.getHealth()==guestHealth,
                    "the domain transition has no player hit");
            fox.shadowFight().phase(BlackFoxShadowPattern.IDLE);
            require(fox.hurt(owner.damageSources().playerAttack(owner),2000),"no specific blade required to expose tether");
            var knot=level.getEntitiesOfClass(BlackFoxCoreEntity.class,fox.getBoundingBox().inflate(4),BlackFoxCoreEntity::shadowTether);
            require(knot.size()==1 && fox.shadowPattern()==BlackFoxShadowPattern.TETHER,"ground-level tether, not a barrage");
            var target=knot.getFirst();
            require(!target.hurt(foreign.damageSources().playerAttack(foreign),1000)
                    && target.hurt(guest.damageSources().playerAttack(guest),4)
                    && fox.shadowPattern()==BlackFoxShadowPattern.RELEASE && BlackFoxEncounters.defeated(fox),
                    "guest can break tether, foreign cannot; release persists");
            require(fox.isAlive() && fox.getHealth()==1 && target.isRemoved()
                    && fox.shadowCenter().distanceToSqr(target.position())<.0001,
                    "purification keeps her alive and starts at the broken knot, not the arena center");
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_SHADOW_PASS: authorized guest frees the living fox, from the position of the broken knot; outsider excluded");
        } finally {
            if(!fox.isRemoved()) BlackFoxEncounters.retire(fox);
        }
    }
    private static void require(boolean ok,String reason){if(!ok)throw new IllegalStateException("Native black boss fixture: "+reason);}
    private NativeBlackBossVerification(){}
}
