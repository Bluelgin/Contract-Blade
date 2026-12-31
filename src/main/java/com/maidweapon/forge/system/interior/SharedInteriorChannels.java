package com.maidweapon.forge.system.interior;

import com.maidweapon.forge.system.contract.ContractChannelStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Logical intrinsic/external channel identity; no synthetic carrier is ever passed to lifecycle. */
final class SharedInteriorChannels {
    static final String EXTERNAL = "MaidWeaponExternalContract";
    static final String SPIRITS = "MaidWeaponIntrinsicSpirits";
    static final String PROJECTION = "MaidWeaponIntrinsicProjection";
    static final String EXTERNAL_ID = "external";

    record Channel(String id, CompoundTag data, boolean active) {}
    static List<Channel> channels(ItemStack stack) {
        List<Channel> result = new ArrayList<>();
        if (!stack.hasTag()) return result;
        var root = stack.getTag();
        String active = root.getString(PROJECTION);
        if (root.contains(EXTERNAL) && !root.contains(EXTERNAL, Tag.TAG_COMPOUND)
                || root.contains(SPIRITS) && !root.contains(SPIRITS, Tag.TAG_COMPOUND))
            throw new IllegalStateException("Malformed channel archive");
        if (root.contains("MaidData") || root.contains("MaidUUID") || root.contains("MaidBindingId")) result.add(new Channel(active.isEmpty() ? EXTERNAL_ID : "intrinsic:" + active, root, true));
        if (active.isEmpty() && root.contains(EXTERNAL, Tag.TAG_COMPOUND))
            throw new IllegalStateException("Ambiguous external archive");
        if (root.contains(EXTERNAL, Tag.TAG_COMPOUND))
            result.add(new Channel(EXTERNAL_ID, root.getCompound(EXTERNAL), false));
        var spirits = root.getCompound(SPIRITS);
        if (spirits.getAllKeys().size() > 64) throw new IllegalStateException("Unknown intrinsic archive");
        for (String id : spirits.getAllKeys()) {
            var entry = spirits.getCompound(id);
            if (entry.contains("Contract", Tag.TAG_COMPOUND)) {
                if (id.equals(active)) throw new IllegalStateException("Ambiguous projected archive");
                result.add(new Channel("intrinsic:" + id, entry.getCompound("Contract"), false));
            }
        }
        return result;
    }

    private static void archive(CompoundTag root, String channel, CompoundTag data) {
        if (EXTERNAL_ID.equals(channel)) {
            if (data.isEmpty()) root.remove(EXTERNAL);
            else root.put(EXTERNAL, data);
        } else {
            String id = channel.substring("intrinsic:".length());
            var spirits = root.getCompound(SPIRITS);
            var entry = spirits.getCompound(id);
            if (data.isEmpty()) entry.remove("Contract");
            else entry.put("Contract", data);
            spirits.put(id, entry);
            root.put(SPIRITS, spirits);
        }
    }

    /** A synchronous swap on the actual physical stack. The previous logical archive holds the
     * previous active payload during the transition, retaining combined NBT budget. */
    static boolean withChannel(ItemStack stack, Channel selected, BooleanSupplier action) {
        if (selected.active()) return action.getAsBoolean();
        var root = stack.getTag();
        String originalProjection = root.getString(PROJECTION);
        String originalChannel = originalProjection.isEmpty() ? EXTERNAL_ID : "intrinsic:" + originalProjection;
        // A legacy duplicate projection is ambiguous; the caller must reconcile it first.
        if (originalChannel.equals(selected.id()) || !originalProjection.isEmpty()
                && !root.getCompound(SPIRITS).contains(originalProjection, Tag.TAG_COMPOUND)) return false;
        if (originalProjection.isEmpty() && root.contains(EXTERNAL) && !EXTERNAL_ID.equals(selected.id())) return false;
        CompoundTag originalActive = ContractChannelStorage.captureContract(stack);
        CompoundTag target = selected.data().copy();
        archive(root, selected.id(), new CompoundTag());
        archive(root, originalChannel, originalActive);
        ContractChannelStorage.restoreContract(stack, target);
        if (EXTERNAL_ID.equals(selected.id())) root.remove(PROJECTION);
        else {
            root.putString(PROJECTION, selected.id().substring("intrinsic:".length()));
            root.putBoolean(com.maidweapon.forge.api.EmbeddedSpiritApi.TAG_DORMANT, false);
        }
        try {
            return action.getAsBoolean();
        } finally {
            // Native capture may replace the stack's root tag, so resolve it again.
            CompoundTag changed = ContractChannelStorage.captureContract(stack);
            if (!EXTERNAL_ID.equals(selected.id())) {
                String dormant = com.maidweapon.forge.api.EmbeddedSpiritApi.TAG_DORMANT;
                if (target.contains(dormant)) changed.put(dormant, target.get(dormant).copy());
                else changed.remove(dormant);
            }
            var current = stack.getOrCreateTag();
            archive(current, selected.id(), changed);
            archive(current, originalChannel, new CompoundTag());
            ContractChannelStorage.restoreContract(stack, originalActive);
            if (originalProjection.isEmpty()) current.remove(PROJECTION);
            else current.putString(PROJECTION, originalProjection);
        }
    }

    private SharedInteriorChannels() {}
}
