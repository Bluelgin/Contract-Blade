package com.maidweapon.port.fox.challenge;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
/** Native slash birth-time physical carrier, never a later held weapon. */
final class BlackFoxAttackTrace{
    record Hit(ServerPlayer owner,ItemStack originalBlade){}
    private static final WeakHashMap<Entity,Hit> BIRTH=new WeakHashMap<>();
    static void capture(Entity projectile,ServerPlayer owner){if(BlackFoxEncounters.get(owner)!=null&&SlashBladeCompat.isSlashBlade(owner.getMainHandItem()))BIRTH.put(projectile,new Hit(owner,owner.getMainHandItem()));}
    static Entity projectile(){return NativeBlackCombatScope.currentProjectile();}
    static Hit current(){
        var hit=BIRTH.get(projectile());if(hit==null)return null;
        for(int i=0;i<hit.owner().getInventory().getContainerSize();i++)if(hit.owner().getInventory().getItem(i)==hit.originalBlade())return hit;
        return null;
    }
    static void clear(){BIRTH.clear();}
    private BlackFoxAttackTrace(){}
}
