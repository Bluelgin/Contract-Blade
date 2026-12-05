package com.maidweapon.port.tlm;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskManager;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.projection.NativeProjection;
import com.maidweapon.port.projection.NativeProjectionService;
import com.mojang.logging.LogUtils;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Optional real SlashBlade state and upstream task registration, not a synthetic combat implementation. */
final class NativeBladeProjectionVerification {
    static void prepare(ItemStack blade) { BladeStateAccess.of(blade).orElseThrow(); }

    static void run(ServerPlayer owner, EntityMaid maid, ItemStack source) {
        var real = BladeStateAccess.of(source).orElseThrow();
        int kills = real.getKillCount(), souls = real.getProudSoulCount(), refine = real.getRefine();
        var originalTask = maid.getTask();
        maid.getMaidBauble().setStackInSlot(0, NativeContent.TASSEL.get().getDefaultInstance());
        check(NativeProjectionService.maintain(owner, maid, source), "initial blade projection");
        var copy = maid.getMainHandItem();
        check(NativeProjection.isCopy(copy) && copy != source, "blade projection isolation");
        var projected = BladeStateAccess.of(copy).orElseThrow();
        real.setKillCount(kills + 3);
        real.setProudSoulCount(souls + 6);
        projected.setKillCount(kills + 4);
        projected.setProudSoulCount(souls + 9);
        projected.setRefine(refine + 1);
        check(NativeProjectionService.maintain(owner, maid, source) && copy == maid.getMainHandItem(),
                "maintained projection identity while players and maid changed blade");
        check(real.getKillCount() == kills + 7 && real.getProudSoulCount() == souls + 15 && real.getRefine() == refine + 1,
                "native blade deltas merged once");
        check(NativeProjectionService.maintain(owner, maid, source)
                && real.getKillCount() == kills + 7 && real.getProudSoulCount() == souls + 15, "no duplicate progress");
        if (ModList.get().isLoaded("true_power_of_maid")) {
            var task = TaskManager.findTask(ResourceLocation.parse("true_power_of_maid:slashblade_attack")).orElseThrow();
            check(task.getClass().getName().startsWith("net.mrqx.slashblade.maidpower."), "real True POWER task");
            LogUtils.getLogger().info("NATIVE_TRUE_POWER_TASK_PASS");
        }
        check(NativeProjectionService.clear(maid) && maid.getMainHandItem().isEmpty()
                && maid.getTask() == originalTask, "blade was safely restored without task changes");
        // Keep the remainder of the generic item identity round-trip a strict byte-for-byte comparison.
        real.setKillCount(kills); real.setProudSoulCount(souls); real.setRefine(refine);
        LogUtils.getLogger().info("NATIVE_SLASHBLADE_PROJECTION_PASS");
    }

    private static void check(boolean value, String condition) {
        if (!value) throw new IllegalStateException("Native weapon verification: " + condition);
    }

    private NativeBladeProjectionVerification() {}
}
