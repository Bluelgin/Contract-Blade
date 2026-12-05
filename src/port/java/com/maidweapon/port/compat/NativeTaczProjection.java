package com.maidweapon.port.compat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.projection.NativeProjection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;

/** Class-loading boundary for the optional, validated TaCZ projection adapter. */
public final class NativeTaczProjection {
    public static final String AUDITED_VERSION = "1.2.0-hotfix";

    public static boolean compatible() {
        return ModList.get().getModContainerById("tacz")
            .map(mod -> AUDITED_VERSION.equals(mod.getModInfo().getVersion().toString())).orElse(false);
    }
    public static boolean supports(ItemStack source) {
        return compatible() && TaczProjectionRuntime.supports(source);
    }
    public static ItemStack prepare(ItemStack source) { return TaczProjectionRuntime.prepare(source); }
    public static boolean maintain(EntityMaid maid, ItemStack source, ItemStack current) {
        return compatible() && TaczProjectionRuntime.maintain(maid, source, current);
    }
    public static void begin(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack projection) {
        TaczProjectionRuntime.begin(owner, maid, source, projection);
    }
    public static void finish(EntityMaid maid) {
        if (compatible()) TaczProjectionRuntime.finish(maid);
    }
    public static IItemHandler ammoView(LivingEntity shooter, IItemHandler local) {
        return shooter instanceof EntityMaid maid && compatible() ? TaczProjectionRuntime.ammoView(maid, local) : local;
    }
    public static Object ammoCapability(LivingEntity shooter, Object original) {
        return original == null || original instanceof IItemHandler
                ? ammoView(shooter, (IItemHandler) original) : original;
    }
    public static int loaded(ItemStack stack) {
        return NativeProjection.isCopy(stack) && compatible() ? TaczProjectionRuntime.loaded(stack) : 0;
    }
    public static void recordSpent(ItemStack stack, int amount) {
        if (amount > 0 && compatible()) TaczProjectionRuntime.recordSpent(stack, amount);
    }
    private NativeTaczProjection() {}
}
