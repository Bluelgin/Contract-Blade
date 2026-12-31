package com.maidweapon.forge.mixin;

import com.maidweapon.forge.system.deployment.ContractDurabilityBridge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The actual native lethal damage branch, not item leave-level, pickup or a destroy event. */
@Mixin(value = ItemEntity.class, remap = false)
public abstract class ContractDroppedCarrierMixin {
    @Unique private ItemStack contractblade$reference = ItemStack.EMPTY;
    @Unique private ItemStack contractblade$snapshot = ItemStack.EMPTY;

    // Native hurt calls ItemStack.onDestroyed immediately before discard on lethal
    // damage. Capture a before/after witness across this mod-extensible callback:
    // replacement, transfer or mutation of the original invalidates the evidence.
    @Group(name = "contractblade$droppedWitness", min = 1, max = 1)
    @Redirect(method = {"hurt", "m_6469_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;)V"),
            require = 0)
    private void contractblade$witness(ItemStack stack, ItemEntity item, DamageSource source, float damage) {
        contractblade$witnessDamage(stack, item, source, false);
    }
    @Group(name = "contractblade$droppedWitness", min = 1, max = 1)
    @Redirect(method = {"hurt", "m_6469_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;m_150924_(Lnet/minecraft/world/entity/item/ItemEntity;)V"),
            require = 0)
    private void contractblade$witnessSrg(ItemStack stack, ItemEntity item, DamageSource source, float damage) {
        contractblade$witnessDamage(stack, item, source, false);
    }
    @Group(name = "contractblade$droppedWitness", min = 1, max = 1)
    @Redirect(method = {"hurt", "m_6469_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/damagesource/DamageSource;)V"),
            require = 0)
    private void contractblade$witnessForge(ItemStack stack, ItemEntity item, DamageSource source) {
        contractblade$witnessDamage(stack, item, source, true);
    }
    @Unique private void contractblade$witnessDamage(ItemStack stack, ItemEntity item, DamageSource source, boolean forgeSourceCallback) {
        contractblade$reference = ItemStack.EMPTY;
        contractblade$snapshot = ItemStack.EMPTY;
        boolean proof = item.level() instanceof net.minecraft.server.level.ServerLevel level
                && level.getEntity(item.getUUID()) == item && !item.isRemoved()
                && stack == item.getItem() && stack.getCount() == 1
                && (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION))
                && com.maidweapon.forge.system.contract.ContractChannelStorage.channels(stack)
                    .stream().anyMatch(channel -> channel.contains("MaidData"));
        ItemStack snapshot = proof ? stack.copy() : ItemStack.EMPTY;
        if (forgeSourceCallback) stack.onDestroyed(item, source);
        else stack.onDestroyed(item);
        if (proof && !item.isRemoved() && item.getItem() == stack
                && snapshot.save(new CompoundTag()).equals(stack.save(new CompoundTag()))) {
            contractblade$reference = stack;
            contractblade$snapshot = snapshot;
        }
    }

    @Group(name = "contractblade$droppedLoss", min = 1, max = 1)
    @Redirect(method = {"hurt", "m_6469_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V"), require = 0)
    private void contractblade$discard(ItemEntity item, DamageSource source, float damage) {
        contractblade$destroyed(item);
    }
    @Group(name = "contractblade$droppedLoss", min = 1, max = 1)
    @Redirect(method = {"hurt", "m_6469_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;m_146870_()V"), require = 0)
    private void contractblade$discardSrg(ItemEntity item, DamageSource source, float damage) {
        contractblade$destroyed(item);
    }
    @Unique private void contractblade$destroyed(ItemEntity item) {
        var real = contractblade$reference;
        var snapshot = contractblade$snapshot;
        contractblade$reference = ItemStack.EMPTY;
        contractblade$snapshot = ItemStack.EMPTY;
        boolean proof = !snapshot.isEmpty() && !item.isRemoved() && item.getItem() == real
                && snapshot.save(new CompoundTag()).equals(real.save(new CompoundTag()));
        item.discard();
        if (proof && item.isRemoved() && item.getRemovalReason() == Entity.RemovalReason.DISCARDED
                && item.getItem() == real)
            ContractDurabilityBridge.publishLoss(item.getServer(), snapshot);
    }
}
