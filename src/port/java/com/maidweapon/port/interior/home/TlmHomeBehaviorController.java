package com.maidweapon.port.interior.home;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;

/** Temporary behavior scope on the SAME maid/brain; refreshBrain restores TLM on release.
 * Only settings are saved for crash recovery, never entity/inventory NBT or a maid copy.
 */
public final class TlmHomeBehaviorController {
    private static final String BACKUP = "ContractHomeBehaviorSettings";
    private static final String BOARD_GAME_MODE = "ContractHomeBoardGame";
    private static final String MANAGED_SEAT = "ContractHomeManagedSeat";
    private static final String NATIVE_LIVING = "ContractHomeNativeLiving";

    public static boolean begin(Mob maid) {
        if (!HomeMaid.isMaidEntity(maid)) return false;
        try {
            if (!restore(maid)) return false;
            if (maid.getPersistentData().contains(BACKUP)) return false;
            Object positions = maid.getClass().getMethod("getSchedulePos").invoke(maid);
            CompoundTag backup = new CompoundTag();
            positions.getClass().getMethod("save", CompoundTag.class).invoke(positions, backup);
            backup.putBoolean("HomeMode", (boolean) maid.getClass().getMethod("isHomeModeEnable").invoke(maid));
            backup.putString("Task", HomeMaid.taskId(maid));
            Object schedule = maid.getClass().getMethod("getSchedule").invoke(maid);
            if (schedule instanceof Enum<?> value) backup.putString("Schedule", value.name());
            backup.putBoolean("Sitting", maid instanceof TamableAnimal tame && tame.isOrderedToSit());
            maid.getPersistentData().put(BACKUP, backup);
            if (!HomeMaid.switchTask(maid, "touhou_little_maid:idle")) {
                restore(maid);
                return false;
            }
            maid.getClass().getMethod("setHomeModeEnable", boolean.class).invoke(maid, true);
            if (maid instanceof TamableAnimal tame) {
                tame.setInSittingPose(false);
                tame.setOrderedToSit(false);
            }
            if (enableNativeLiving(maid, maid.blockPosition())) return true;
            restore(maid);
            return false;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            if ((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.home.validation"))) unsupported.printStackTrace();
            restore(maid);
            return false;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean setSchedule(Mob maid, String name) throws ReflectiveOperationException {
        Object current = maid.getClass().getMethod("getSchedule").invoke(maid);
        if (!(current instanceof Enum<?>)) return false;
        Class scheduleClass = current.getClass();
        Object value = Enum.valueOf((Class) scheduleClass.asSubclass(Enum.class), name);
        maid.getClass().getMethod("setSchedule", scheduleClass).invoke(maid, value);
        return true;
    }

    /** Retain TLM's real CORE/IDLE/REST goals, sensors and random strolling.
     * Minecraft time uses the native schedule; custom clocks are explicitly opt-in. */
    public static boolean enableNativeLiving(Mob maid, BlockPos homeCenter) {
        if (!maid.getPersistentData().contains(BACKUP)) return false;
        try {
            if (!HomeMaid.switchTask(maid, "touhou_little_maid:idle")) return false;
            maid.getClass().getMethod("setHomeModeEnable", boolean.class).invoke(maid, true);
            center(maid, homeCenter);
            if (!setSchedule(maid, "DAY") || !refreshNativeBrain(maid)) return false;
            maid.getPersistentData().putBoolean(NATIVE_LIVING, true);
            return true;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            com.mojang.logging.LogUtils.getLogger().warn("[ContractHome] Native living unavailable for {}", maid.getUUID(), unsupported);
            return false;
        }
    }

    public static void syncNativeClock(Mob maid, boolean night) {
        Activity activity = night ? Activity.REST : Activity.IDLE;
        // A constant per-brain schedule lets the native updater run unchanged,
        // without reading a different plot's shared dimension day/night.
        maid.getBrain().setSchedule(new net.minecraft.world.entity.schedule.ScheduleBuilder(
                new net.minecraft.world.entity.schedule.Schedule()).changeActivityAt(0, activity).build());
        if (!night && maid.isSleeping()) maid.stopSleeping();
        if (night && maid.isPassenger()) {
            releaseManagedSeat(maid);
            maid.stopRiding();
        }
        if (!maid.isPassenger()) maid.getBrain().setActiveActivityIfPossible(activity);
    }

    public static boolean isNativeLiving(Mob maid) { return maid.getPersistentData().getBoolean(NATIVE_LIVING); }

    private static boolean refreshNativeBrain(Mob maid) throws ReflectiveOperationException {
        maid.getClass().getMethod("refreshBrain", ServerLevel.class)
                .invoke(maid, (ServerLevel) maid.level());
        return true;
    }

    public static void center(Mob maid, BlockPos pos) throws ReflectiveOperationException {
        Object positions = maid.getClass().getMethod("getSchedulePos").invoke(maid);
        for (String method : new String[]{"setWorkPos", "setIdlePos", "setSleepPos"})
            positions.getClass().getMethod(method, BlockPos.class).invoke(positions, pos);
        positions.getClass().getMethod("setDimension", net.minecraft.resources.ResourceLocation.class)
                .invoke(positions, maid.level().dimension().location());
        positions.getClass().getMethod("setConfigured", boolean.class).invoke(positions, true);
    }

    public static boolean homeMealSupported() {
        try {
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.task.MaidHomeMealTask")
                    .getConstructor();
            return true;
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    public static void holdManagedSeat(Mob maid, Entity seat) {
        if (seat != null) maid.getPersistentData().putUUID(MANAGED_SEAT, seat.getUUID());
    }

    public static boolean shouldKeepManagedSeat(Mob maid, Entity seat) {
        if (seat == null || !seat.isAlive()
                || !maid.level().dimension().equals(
                        com.maidweapon.port.interior.NativeInteriorService.DIMENSION)
                || (!com.maidweapon.port.interior.home.ContractHomeRuntime.bridgeNativeSeat(maid, seat)
                    && (!usesCustomClock(maid) || !maid.getPersistentData().hasUUID(MANAGED_SEAT)
                        || !maid.getPersistentData().getUUID(MANAGED_SEAT).equals(seat.getUUID())))) {
            return false;
        }
        // Only bridge TLM's world-time schedule mismatch. Emergency behavior must
        // be able to dismount immediately instead of waiting for the 1-second
        // Home Runtime safety tick.
        return maid.hurtTime <= 0 && !maid.isOnFire() && maid.getAirSupply() >= 200
                && maid.getTarget() == null && !maid.isLeashed();
    }

    private static boolean usesCustomClock(Mob maid) {
        return com.maidweapon.port.interior.home.ContractHomeRuntime.usesCustomClock(maid);
    }

    public static void releaseManagedSeat(Mob maid) {
        maid.getPersistentData().remove(MANAGED_SEAT);
    }

    public static void clearWalk(Mob maid) {
        maid.getNavigation().stop();
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
        maid.getBrain().eraseMemory(MemoryModuleType.PATH);
    }

    public static boolean restore(Mob maid) {
        if (maid.isRemoved()) return false;
        CompoundTag backup = maid.getPersistentData().getCompound(BACKUP);
        if (backup.isEmpty()) {
            maid.getPersistentData().remove(NATIVE_LIVING);
            maid.getPersistentData().remove(BOARD_GAME_MODE);
            maid.getPersistentData().remove(MANAGED_SEAT);
            return true;
        }
        maid.getPersistentData().remove(MANAGED_SEAT);
        if (maid.isSleeping()) maid.stopSleeping();
        if (maid.isPassenger()) maid.stopRiding();
        clearWalk(maid);
        try {
            if (backup.contains("Schedule") && !setSchedule(maid, backup.getString("Schedule"))) return false;
            maid.getClass().getMethod("setHomeModeEnable", boolean.class)
                    .invoke(maid, backup.getBoolean("HomeMode"));
            Object positions = maid.getClass().getMethod("getSchedulePos").invoke(maid);
            positions.getClass().getMethod("load", CompoundTag.class, HomeMaid.maidClass())
                    .invoke(positions, backup, maid);
            if (!HomeMaid.switchTask(maid, backup.getString("Task"))) return false;
            if (maid instanceof TamableAnimal tame) {
                tame.setInSittingPose(backup.getBoolean("Sitting"));
                tame.setOrderedToSit(backup.getBoolean("Sitting"));
            }
            maid.getClass().getMethod("refreshBrain", ServerLevel.class)
                    .invoke(maid, (ServerLevel) maid.level());
            maid.getPersistentData().remove(BOARD_GAME_MODE);
            maid.getPersistentData().remove(MANAGED_SEAT);
            maid.getPersistentData().remove(BACKUP);
            maid.getPersistentData().remove(NATIVE_LIVING);
            return true;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            if ((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.home.validation"))) unsupported.printStackTrace();
            return false;
        }
    }

    private TlmHomeBehaviorController() {}
}
