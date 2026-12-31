package com.maidweapon.port.interior.home;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

final class HomeMaid {
    private HomeMaid() {}
    static boolean isMaidEntity(Mob mob) { return mob instanceof EntityMaid; }
    static boolean isOwnedMaid(Mob mob,Player player) {
        return mob instanceof EntityMaid maid && player.getUUID().equals(maid.getOwnerUUID());
    }
    static int favorability(Mob mob) { return ((EntityMaid)mob).getFavorability(); }
    static Class<EntityMaid> maidClass() { return EntityMaid.class; }
    static String taskId(Mob mob) { return ((EntityMaid)mob).getTask().getUid().toString(); }
    static boolean switchTask(Mob mob,String id) {
        var task=TaskManager.findTask(ResourceLocation.parse(id)).orElse(null);
        if (task==null || !(mob instanceof EntityMaid maid)) return false;
        if (!maid.getTask().getUid().equals(task.getUid())) maid.setTask(task);
        return maid.getTask().getUid().equals(task.getUid());
    }
}
