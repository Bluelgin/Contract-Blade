package com.maidweapon.port.compat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.logging.LogUtils;
import com.maidweapon.port.projection.NativeProjection;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.items.IItemHandler;
import java.lang.reflect.Method;
import net.neoforged.fml.ModList;

/** Rebuilds the native Maid Spell loadout at equipment boundaries, never every tick. */
public final class NativeSpellProjection {
    public static boolean refresh(EntityMaid maid) {
        if (maid.level().isClientSide() || !ModList.get().isLoaded("touhou_little_maid_spell")
                || Api.INSTANCE == null) return false;
        return Api.INSTANCE.refresh(maid);
    }

    /** Optional owner spell gear. An absent or incompatible Curios version leaves the maid's own offhand intact. */
    public static ItemStack accessory(ServerPlayer owner, NativeWeaponProviders.Kind kind) {
        if (!NativeWeaponProviders.isMagic(kind) || !ModList.get().isLoaded("touhou_little_maid_spell")
                || !ModList.get().isLoaded("curios") || CuriosApi.INSTANCE == null) return ItemStack.EMPTY;
        return CuriosApi.INSTANCE.accessory(owner, kind);
    }

    public static ItemStack copyHandItem(ItemStack original, NativeWeaponProviders.Kind kind) {
        var copy = NativeProjection.copy(original);
        if (kind == NativeWeaponProviders.Kind.GOETY && copy.has(DataComponents.CUSTOM_DATA))
            CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> {
                tag.remove("FocusBagID");
                tag.remove("BoundFocusBag");
            });
        return copy;
    }

    private record CuriosApi(Method inventory, Method equipped) {
        private static final CuriosApi INSTANCE = resolve();
        private static CuriosApi resolve() {
            try {
                ClassLoader loader = NativeSpellProjection.class.getClassLoader();
                return new CuriosApi(Class.forName("top.theillusivec4.curios.api.CuriosApi", false, loader)
                        .getMethod("getCuriosInventory", LivingEntity.class),
                    Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler", false, loader)
                        .getMethod("getEquippedCurios"));
            } catch (ReflectiveOperationException | LinkageError incompatible) {
                return null;
            }
        }
        private ItemStack accessory(ServerPlayer owner, NativeWeaponProviders.Kind kind) {
            try {
                if (!(inventory.invoke(null, owner) instanceof Optional<?> current) || current.isEmpty()
                        || !(equipped.invoke(current.get()) instanceof IItemHandler slots)) return ItemStack.EMPTY;
                for (int i = 0; i < Math.min(slots.getSlots(), 128); i++) {
                    var stack = slots.getStackInSlot(i);
                    if (stack.isEmpty() || NativeProjection.isCopy(stack)) continue;
                    var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    var path = id.getPath();
                    boolean relevant = switch (kind) {
                        case GOETY -> id.getNamespace().equals("goety") && (path.equals("focus_bag") || path.equals("focus_pack"));
                        case IRONS -> id.getNamespace().equals("irons_spellbooks")
                                && (path.contains("spellbook") || path.contains("spell_book"));
                        case MAID_SPELL -> id.getNamespace().equals("touhou_little_maid_spell") && path.contains("book");
                        default -> false;
                    };
                    if (relevant) return stack;
                }
            } catch (ReflectiveOperationException | LinkageError incompatible) {
                // Do not touch equipment when the optional inventory API is unavailable.
            }
            return ItemStack.EMPTY;
        }
    }

    private record Api(Method manager, Method stop, Method init) {
        private static final Api INSTANCE = resolve();
        private static boolean reported;
        private static Api resolve() {
            try {
                var type = Class.forName("com.github.yimeng261.maidspell.spell.manager.SpellBookManager", false,
                        NativeSpellProjection.class.getClassLoader());
                return new Api(type.getMethod("getOrCreateManager", EntityMaid.class),
                        type.getMethod("stopAllCasting", EntityMaid.class),
                        type.getMethod("initSpellBooks", EntityMaid.class));
            } catch (ReflectiveOperationException | LinkageError incompatible) {
                warn(incompatible);
                return null;
            }
        }
        private boolean refresh(EntityMaid maid) {
            try {
                var service = manager.invoke(null, maid);
                stop.invoke(service, maid);
                init.invoke(service, maid);
                return true;
            } catch (ReflectiveOperationException | LinkageError incompatible) {
                warn(incompatible);
                return false;
            }
        }
        private static void warn(Throwable problem) {
            if (reported) return;
            reported = true;
            LogUtils.getLogger().warn("Optional Maid Spell projection refresh unavailable", problem);
        }
    }

    private NativeSpellProjection() {}
}
