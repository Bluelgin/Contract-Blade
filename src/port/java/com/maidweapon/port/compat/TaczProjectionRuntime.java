package com.maidweapon.port.compat;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.projection.NativeProjection;
import com.maidweapon.port.storage.NativeChannelService;
import com.tacz.guns.api.DefaultAssets;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IAmmo;
import com.tacz.guns.api.item.IAmmoBox;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz.guns.resource.pojo.data.gun.Bolt;
import com.tacz.guns.resource.pojo.data.gun.FeedType;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** Owns only the disposable gun's native ammo; never copies or spends the source gun's magazine. */
public final class TaczProjectionRuntime {
    private static final int MAX_LOAD = 4096;
    private static final Map<EntityMaid, Session> ACTIVE = new WeakHashMap<>();
    private static final Map<ItemStack, Session> BY_COPY = new IdentityHashMap<>();

    private static final class Session {
        final ServerPlayer owner;
        final EntityMaid maid;
        final ItemStack source;
        final ItemStack copy;
        final ItemStack shape;
        int paid;
        Session(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack copy) {
            this.owner = owner; this.maid = maid; this.source = source; this.copy = copy;
            this.shape = prepare(source);
        }
        boolean valid() {
            return carrierValid() && owner.distanceToSqr(maid) <= 64 * 64
                    && com.maidweapon.port.projection.NativeProjectionService.mode(maid).weapon()
                    && !com.maidweapon.port.companion.NativeCompanionService.resident(maid);
        }
        boolean carrierValid() {
            if (maid.isRemoved() || !maid.isAlive() || !owner.isAlive() || owner.isSpectator()
                    || !owner.getServer().isSameThread() || owner.level() != maid.level()
                    || maid.getMainHandItem() != copy
                    || !NativeProjection.isCopy(copy)) return false;
            for (int i = 0; i < owner.getInventory().getContainerSize(); i++) {
                if (owner.getInventory().getItem(i) == source)
                    return NativeChannelService.selectedLive(owner.getServer(), owner.getUUID(), source) == maid;
            }
            return false;
        }
    }

    static boolean supports(ItemStack source) {
        var gun = IGun.getIGunOrNull(source);
        return gun != null && TimelessAPI.getCommonGunIndex(gun.getGunId(source)).isPresent();
    }

    static ItemStack prepare(ItemStack source) {
        var copy = NativeProjection.copy(source);
        var gun = IGun.getIGunOrNull(copy);
        if (gun == null) return ItemStack.EMPTY;
        gun.setCurrentAmmoCount(copy, 0);
        gun.setBulletInBarrel(copy, false);
        if (gun.useDummyAmmo(source)) gun.setDummyAmmoAmount(copy, 0);
        return copy;
    }
    static boolean maintain(EntityMaid maid, ItemStack source, ItemStack current) {
        var session = ACTIVE.get(maid);
        if (session == null) return false;
        if (session.source == source && session.copy == current && session.valid()
                && ItemStack.isSameItemSameComponents(session.shape, prepare(source))) {
            refreshDummy(session);
            return true;
        }
        finish(maid);
        return false;
    }
    static void begin(ServerPlayer owner, EntityMaid maid, ItemStack source, ItemStack projection) {
        finish(maid);
        var session = new Session(owner, maid, source, projection);
        ACTIVE.put(maid, session);
        BY_COPY.put(projection, session);
        refreshDummy(session);
    }

    private static void refreshDummy(Session session) {
        var gun = IGun.getIGunOrNull(session.copy);
        if (gun != null && gun.useDummyAmmo(session.copy)) {
            int current = gun.useDummyAmmo(session.source) ? gun.getDummyAmmoAmount(session.source) : 0;
            if (gun.getDummyAmmoAmount(session.copy) != current) gun.setDummyAmmoAmount(session.copy, current);
        }
    }

    public static int consumeDummy(ItemStack copy, int requested) {
        var session = BY_COPY.get(copy);
        if (session == null || requested <= 0 || !session.valid()) return 0;
        var gun = IGun.getIGunOrNull(copy);
        if (gun == null || !gun.useDummyAmmo(copy) || !gun.useDummyAmmo(session.source)) return 0;
        int before = gun.getDummyAmmoAmount(session.source);
        int take = Math.min(Math.min(before, MAX_LOAD), requested);
        gun.setDummyAmmoAmount(session.source, before - take);
        int paid = Math.min(take, Math.max(0, before - gun.getDummyAmmoAmount(session.source)));
        if (!gun.useInventoryAmmo(copy)) account(session, copy, paid);
        refreshDummy(session);
        session.owner.getInventory().setChanged();
        return paid;
    }

    private static void account(Session session, ItemStack gun, int physicallyDebited) {
        session.paid = Math.min(MAX_LOAD, Math.min(session.paid, loaded(gun)) + physicallyDebited);
    }
    static void finish(EntityMaid maid) {
        var session = ACTIVE.remove(maid);
        if (session == null) return;
        BY_COPY.remove(session.copy);
        if (!session.carrierValid() || session.paid <= 0) return;
        var gun = IGun.getIGunOrNull(session.copy);
        if (gun == null || gun.useInventoryAmmo(session.copy)) return;
        var index = TimelessAPI.getCommonGunIndex(gun.getGunId(session.copy)).orElse(null);
        if (index == null || index.getGunData().getReloadData().isInfinite()
                || index.getGunData().getReloadData().getType() == FeedType.FUEL) return;
        var ammo = TimelessAPI.getCommonAmmoIndex(index.getGunData().getAmmoId()).orElse(null);
        int count = Math.min(Math.min(loaded(session.copy), session.paid), MAX_LOAD);
        if (count <= 0 || (!gun.useDummyAmmo(session.copy) && (ammo == null || ammo.getStackSize() <= 0))) return;
        // Remove the temporary balance before giving anything back. An unloaded/restarted copy is not credited.
        gun.setCurrentAmmoCount(session.copy, 0);
        gun.setBulletInBarrel(session.copy, false);
        session.paid = 0;
        if (gun.useDummyAmmo(session.copy)) {
            if (gun.useDummyAmmo(session.source)) {
                gun.addDummyAmmoAmount(session.source, count);
                session.owner.getInventory().setChanged();
            }
            gun.setDummyAmmoAmount(session.copy, 0);
            return;
        }
        while (count > 0) {
            int batch = Math.min(count, ammo.getStackSize());
            ItemHandlerHelper.giveItemToPlayer(session.owner,
                    AmmoItemBuilder.create().setId(index.getGunData().getAmmoId()).setCount(batch).build());
            count -= batch;
        }
    }
    static int loaded(ItemStack stack) {
        var gun = IGun.getIGunOrNull(stack);
        if (gun == null) return 0;
        var index = TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).orElse(null);
        boolean chamber = index != null && index.getGunData().getBolt() != Bolt.OPEN_BOLT && gun.hasBulletInBarrel(stack);
        return (int)Math.min(MAX_LOAD, Math.max(0L, gun.getCurrentAmmoCount(stack)) + (chamber ? 1L : 0L));
    }
    static void recordSpent(ItemStack copy, int count) {
        var session = BY_COPY.get(copy);
        if (session != null) session.paid = Math.max(0, session.paid - count);
    }

    static IItemHandler ammoView(EntityMaid maid, IItemHandler local) {
        var session = ACTIVE.get(maid);
        // Do not let an untracked (e.g. persisted) projection spend real ammo.
        if (NativeProjection.isCopy(maid.getMainHandItem()) && IGun.getIGunOrNull(maid.getMainHandItem()) != null)
            return session != null && session.valid() ? new AmmoView(session, local) : new AmmoView(null, null);
        return local;
    }

    public static final class AmmoView implements IItemHandler {
        private final Session session;
        private final IItemHandler owner;
        private final IItemHandler local;
        AmmoView(Session session, IItemHandler local) {
            this.session = session;
            this.owner = session == null ? null : new InvWrapper(session.owner.getInventory());
            this.local = local;
        }
        private int ownerSlots() { return owner == null ? 0 : owner.getSlots(); }
        @Override public int getSlots() { return ownerSlots() + (local == null ? 0 : local.getSlots()); }
        private IItemHandler backing(int slot) { return slot < ownerSlots() ? owner : local; }
        private int index(int slot) { return slot < ownerSlots() ? slot : slot - ownerSlots(); }
        @Override public ItemStack getStackInSlot(int slot) {
            if (session == null || slot < 0 || slot >= getSlots() || !session.valid()) return ItemStack.EMPTY;
            var stack = backing(slot).getStackInSlot(index(slot));
            if (NativeProjection.isCopy(stack)) return ItemStack.EMPTY;
            if (stack.getItem() instanceof IAmmo) return stack;
            if (stack.getItem() instanceof IAmmoBox box && box.getAmmoCount(stack) > 0) return stack;
            return ItemStack.EMPTY;
        }

        public int consume(ItemStack gun, int asked) {
            if (session == null || session.copy != gun || asked <= 0 || !session.valid()) return 0;
            int remaining = Math.min(asked, MAX_LOAD);
            int limit = remaining;
            int paid = 0;
            for (int slot = 0; slot < getSlots() && remaining > 0; slot++) {
                var stack = getStackInSlot(slot);
                if (stack.getItem() instanceof IAmmo ammo && ammo.isAmmoOfGun(gun, stack)) {
                    int debited = Math.min(remaining, extractItem(slot, remaining, false).getCount());
                    paid += debited;
                    remaining -= debited;
                } else if (stack.getItem() instanceof IAmmoBox box && box.isAmmoBoxOfGun(gun, stack)
                        && backing(slot).getStackInSlot(index(slot)) == stack) {
                    int before = box.getAmmoCount(stack);
                    if (box.isCreative(stack) || box.isAllTypeCreative(stack)) {
                        remaining -= Math.min(before, remaining); // Free native supply never earns a refund.
                        continue;
                    }
                    box.setAmmoCount(stack, before - Math.min(before, remaining));
                    int after = Math.max(0, box.getAmmoCount(stack));
                    if (after == 0) box.setAmmoId(stack, DefaultAssets.EMPTY_AMMO_ID);
                    int debited = Math.min(remaining, Math.max(0, before - after));
                    paid += debited;
                    remaining -= debited;
                    if (slot < ownerSlots()) session.owner.getInventory().setChanged();
                }
            }
            int granted = limit - remaining;
            var api = IGun.getIGunOrNull(gun);
            if (api != null && !api.useInventoryAmmo(gun))
                account(session, gun, paid);
            return granted;
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!(getStackInSlot(slot).getItem() instanceof IAmmo)) return ItemStack.EMPTY;
            return backing(slot).extractItem(index(slot), amount, simulate);
        }
        @Override public int getSlotLimit(int slot) { return 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
    }
    private TaczProjectionRuntime() {}
}
