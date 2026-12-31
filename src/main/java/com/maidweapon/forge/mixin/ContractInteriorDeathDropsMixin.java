package com.maidweapon.forge.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.maidweapon.forge.system.interior.ContractInteriorDeathRecovery;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import com.maidweapon.forge.system.interior.ContractInteriorService;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Collection;

/** After all event priorities (including later LOWEST listeners), before native spawn. */
@Mixin(value = ForgeHooks.class, remap = false)
public abstract class ContractInteriorDeathDropsMixin {
    // ServerPlayer identity, not UUID: a fresh respawn is never an old death.
    @Unique private static final java.util.Map<ServerPlayer, Boolean> contractblade$qualifiedDeaths =
            new java.util.WeakHashMap<>();

    @WrapMethod(method = "onLivingDeath(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;)Z", remap = false)
    private static boolean contractblade$qualify(LivingEntity entity, DamageSource source, Operation<Boolean> original) {
        boolean canceled = original.call(entity, source);
        if (entity instanceof ServerPlayer player && player.getServer() != null && player.getServer().isSameThread()) {
            contractblade$qualifiedDeaths.remove(player);
            // Capture the actual native death condition before any drop-event
            // listener can change global rules. The native path is about to run.
            if (!canceled && ContractInteriorService.isInside(player)
                    && !player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY))
                contractblade$qualifiedDeaths.put(player, true);
        }
        return canceled;
    }

    @WrapMethod(method = "onLivingDrops(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;Ljava/util/Collection;IZ)Z", remap = false)
    private static boolean contractblade$escrow(LivingEntity entity, DamageSource source,
            Collection<ItemEntity> drops, int looting, boolean recentlyHit, Operation<Boolean> original) {
        boolean qualified = entity instanceof ServerPlayer player && player.getServer() != null
                && player.getServer().isSameThread()
                && Boolean.TRUE.equals(contractblade$qualifiedDeaths.remove(player));
        boolean canceled = original.call(entity, source, drops, looting, recentlyHit);
        if (!canceled && qualified && entity instanceof ServerPlayer player)
            ContractInteriorDeathRecovery.capture(player, drops);
        return canceled;
    }
}
