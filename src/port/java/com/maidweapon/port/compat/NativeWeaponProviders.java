package com.maidweapon.port.compat;

import java.lang.reflect.Method;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Optional 1.21.1 weapon APIs. Loading this class never requires a provider jar. */
public final class NativeWeaponProviders {
    public enum Kind { NONE, TACZ, IRONS, GOETY, MAID_SPELL }

    public static Kind classify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Kind.NONE;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var path = id.getPath();
        if (loaded("tacz") && Tacz.GUN.test(stack)) return Kind.TACZ;
        return switch (id.getNamespace()) {
            case "irons_spellbooks" -> loaded("irons_spellbooks")
                    && (path.contains("staff") || path.contains("wand") || path.contains("spell_book")
                        || path.contains("spellbook") || Iron.CONTAINER.test(stack)) ? Kind.IRONS : Kind.NONE;
            case "goety" -> loaded("goety")
                    && (path.contains("wand") || path.contains("staff") || path.endsWith("_focus"))
                    ? Kind.GOETY : Kind.NONE;
            case "touhou_little_maid_spell" -> loaded("touhou_little_maid_spell")
                    && (path.contains("book") || path.contains("crystal")) ? Kind.MAID_SPELL : Kind.NONE;
            default -> Kind.NONE;
        };
    }

    public static boolean isMagic(Kind kind) {
        return kind == Kind.IRONS || kind == Kind.GOETY || kind == Kind.MAID_SPELL;
    }

    private static boolean loaded(String id) { return ModList.get().isLoaded(id); }

    private static final class Tacz {
        static final Predicate<ItemStack> GUN = query("com.tacz.guns.api.item.IGun", "getIGunOrNull", false);
    }
    private static final class Iron {
        static final Predicate<ItemStack> CONTAINER = query(
                "io.redspace.ironsspellbooks.api.spells.ISpellContainer", "isSpellContainer", true);
    }

    private static Predicate<ItemStack> query(String className, String methodName, boolean booleanResult) {
        try {
            Method access = Class.forName(className, false, NativeWeaponProviders.class.getClassLoader())
                    .getMethod(methodName, ItemStack.class);
            return stack -> {
                try {
                    Object result = access.invoke(null, stack);
                    return booleanResult ? Boolean.TRUE.equals(result) : result != null;
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return stack -> false;
        }
    }

    private NativeWeaponProviders() {}
}
