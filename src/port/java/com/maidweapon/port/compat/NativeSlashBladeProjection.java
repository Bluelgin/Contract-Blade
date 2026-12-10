package com.maidweapon.port.compat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.projection.NativeProjection;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.Map;
import java.util.WeakHashMap;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.capability.slashblade.SlashBladeDataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Shares persistent blade progress, never player combo/runtime state or the contract itself. */
public final class NativeSlashBladeProjection {
    public static ItemStack copyForHand(ItemStack source) {
        return NativeSlashBladeSupport.isBlade(source) ? Api.copyForHand(source) : NativeProjection.copy(source);
    }

    /** Called while the projection is on the same maid and an authoritative live carrier was resolved. */
    public static boolean maintain(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack current) {
        if (NativeSlashBladeSupport.isBlade(source)) return Api.maintain(owner, maid, source, current);
        if (NativeSlashBladeSupport.loaded()) Api.finish(maid);
        return false;
    }

    public static void begin(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack projection) {
        if (NativeSlashBladeSupport.isBlade(source)) Api.begin(owner, maid, source, projection);
    }

    /** Read-only proof that the maid is using this owner's actual live projected blade. */
    public static boolean matches(ServerPlayer owner, EntityMaid maid, ItemStack source) {
        return NativeSlashBladeSupport.isBlade(source) && Api.matches(owner, maid, source);
    }

    /** Never write to an item no longer physically present in its owner's inventory. */
    public static void finish(EntityMaid maid) {
        if (NativeSlashBladeSupport.loaded()) Api.finish(maid);
    }

    private static final class Api {
        private record Progress(int souls, int kills, int refine, int damage, boolean broken) {}
        private record Session(ServerPlayer owner, ItemStack source, ItemStack projection, Progress baseline, ItemStack shape) {}
        private static final Map<EntityMaid, Session> ACTIVE = new WeakHashMap<>();

        static ItemStack copyForHand(ItemStack source) {
            var copy = NativeProjection.copy(source);
            copy.remove(SlashBladeDataComponents.BLADE_RUNTIME_STATE.get());
            return copy;
        }

        static void begin(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack projection) {
            BladeStateAccess.of(projection);
            ACTIVE.put(maid, new Session(owner, source, projection, progress(projection), copyForHand(source)));
        }

        static boolean matches(ServerPlayer owner, EntityMaid maid, ItemStack source) {
            var s = ACTIVE.get(maid);
            return s != null && s.owner() == owner && s.source() == source
                    && s.projection() == maid.getMainHandItem() && NativeProjection.isCopy(s.projection());
        }

        static boolean maintain(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack current) {
            var s = ACTIVE.get(maid);
            if (s == null) return false;
            if (s.owner() != owner || s.source() != source || s.projection() != current || !NativeProjection.isCopy(current)) {
                finish(maid);
                return false;
            }
            boolean sameShape = ItemStack.isSameItemSameComponents(s.shape(), copyForHand(source));
            Progress merged = sync(s);
            if (sameShape || sameNativeStyle(s.shape(), source)) {
                ACTIVE.put(maid, new Session(owner, source, current, merged, copyForHand(source)));
                return true;
            }
            ACTIVE.remove(maid);
            return false;
        }

        // Ignore only the progress fields: unrelated modifications made by the owner must update the maid's blade.
        private static boolean sameNativeStyle(ItemStack previous, ItemStack source) {
            var a = previous.copy();
            var b = copyForHand(source);
            if (BladeStateAccess.of(a).isEmpty() || BladeStateAccess.of(b).isEmpty()) return false;
            var neutral = new Progress(0, 0, 0, 0, false);
            update(a, neutral); update(b, neutral);
            return ItemStack.isSameItemSameComponents(a, b);
        }

        static void finish(EntityMaid maid) {
            var s = ACTIVE.remove(maid);
            if (s == null || maid.getMainHandItem() != s.projection() || !NativeProjection.isCopy(s.projection())
                    || s.owner().level() != maid.level() || !s.owner().getUUID().equals(maid.getOwnerUUID())) return;
            var owner = s.owner();
            for (int i = 0; i < owner.getInventory().getContainerSize(); i++) {
                if (s.source() != owner.getInventory().getItem(i)) continue;
                if (NativeChannelService.selectedLive(owner.getServer(), owner.getUUID(), s.source()) == maid) sync(s);
                return;
            }
        }

        private static Progress sync(Session s) {
            var a = progress(s.source()); var b = progress(s.projection()); var base = s.baseline();
            var merged = new Progress(merge(a.souls(), b.souls(), base.souls(), Integer.MAX_VALUE),
                    merge(a.kills(), b.kills(), base.kills(), Integer.MAX_VALUE),
                    merge(a.refine(), b.refine(), base.refine(), Integer.MAX_VALUE),
                    merge(a.damage(), b.damage(), base.damage(), Math.max(0, s.source().getMaxDamage())),
                    b.broken() != base.broken() ? b.broken() : a.broken());
            if (!merged.equals(a)) update(s.source(), merged);
            if (!merged.equals(b)) update(s.projection(), merged);
            return merged;
        }

        private static int merge(int real, int projected, int baseline, int maximum) {
            return (int) Math.clamp((long) real + projected - baseline, 0L, maximum);
        }

        private static Progress progress(ItemStack stack) {
            var data = BladeStateAccess.getDataOrDefault(stack);
            return new Progress(data.proudSoul(), data.killCount(), data.refine(), stack.getDamageValue(), data.broken());
        }

        private static void update(ItemStack stack, Progress value) {
            // Keep the public state interface: 2.2.2 added record fields behind BladeStateData.
            var state = BladeStateAccess.of(stack).orElseThrow();
            if (state.getProudSoulCount() != value.souls()) state.setProudSoulCount(value.souls());
            if (state.getKillCount() != value.kills()) state.setKillCount(value.kills());
            if (state.getRefine() != value.refine()) state.setRefine(value.refine());
            if (state.isBroken() != value.broken()) state.setBroken(value.broken());
            if (stack.isDamageableItem()) stack.setDamageValue(value.damage());
        }
    }

    private NativeSlashBladeProjection() {}
}
