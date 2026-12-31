package com.maidweapon.port.fox;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** NeoForge equivalent of Forge's player-scoped, transient fox growth modifiers. */
public final class NativeFoxAttributes {
    public static void apply(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation key, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        var current = instance.getModifier(key);
        var operation = AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
        if (current != null && current.amount() == amount && current.operation() == operation) return;
        if (current != null) instance.removeModifier(key);
        if (Double.isFinite(amount) && amount > 0)
            instance.addTransientModifier(new AttributeModifier(key, amount, operation));
    }

    public static boolean present(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation key) {
        var instance = player.getAttribute(attribute);
        return instance != null && instance.getModifier(key) != null;
    }

    private NativeFoxAttributes() { }
}
