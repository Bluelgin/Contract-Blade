package com.maidweapon.port.interior;

import com.maidweapon.port.fox.challenge.BlackFoxPlayerCheckpoint;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

/**
 * The inventory and undelivered stacks share ONE native player checkpoint.
 * No independent world journal can be replayed against an already-delivered inventory.
 * NeoForge carries PlayerPersisted across death/End clones and saves it in the UUID file.
 */
public final class NativeInteriorDeathRecovery {
    public static final String KEY = "MaidWeaponInteriorDeaths";
    private static final Set<ServerPlayer> BUSY = Collections.newSetFromMap(new IdentityHashMap<>());
    private record Receipt(UUID id, List<ItemStack> items) {}

    private static List<Receipt> load(ServerPlayer p) {
        var persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY)) return new ArrayList<>();
        var tag = persisted.getCompound(KEY);
        if (tag.getInt("schema") != 1 || !(tag.get("receipts") instanceof ListTag entries))
            throw new IllegalArgumentException("Invalid interior death data");
        var receipts = new ArrayList<Receipt>();
        var ids = new HashSet<UUID>();
        for (Tag raw : entries) {
            if (!(raw instanceof CompoundTag entry) || !entry.hasUUID("id")
                    || !(entry.get("items") instanceof ListTag stacks) || stacks.isEmpty()
                    || !ids.add(entry.getUUID("id"))) throw new IllegalArgumentException("Invalid interior death receipt");
            var items = new ArrayList<ItemStack>();
            for (Tag stack : stacks) {
                var item = ItemStack.parse(p.registryAccess(), stack).orElseThrow();
                if (item.isEmpty()) throw new IllegalArgumentException("Empty recovered item");
                items.add(item);
            }
            receipts.add(new Receipt(entry.getUUID("id"), items));
        }
        return receipts;
    }

    private static void save(ServerPlayer p, List<Receipt> receipts) {
        var persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy();
        var tag = new CompoundTag();
        tag.putInt("schema", 1);
        var entries = new ListTag();
        for (var receipt : receipts) {
            var entry = new CompoundTag();
            entry.putUUID("id", receipt.id());
            var items = new ListTag();
            for (var stack : receipt.items()) items.add(stack.save(p.registryAccess()));
            entry.put("items", items);
            entries.add(entry);
        }
        tag.put("receipts", entries);
        if (receipts.isEmpty()) persisted.remove(KEY);
        else persisted.put(KEY, tag);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Called only after the complete native event post returns; cancellation wins over all custody. */
    public static void afterDrops(ServerPlayer p, Collection<ItemEntity> drops, boolean canceled) {
        if (canceled || !NativeInteriorService.inside(p)
                || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            NativeInteriorService.deathDrops(p, List.of());
            return;
        }
        if (!p.getServer().isSameThread() || !BUSY.add(p)) return;
        try {
            var originals = Collections.<ItemEntity>newSetFromMap(new IdentityHashMap<>());
            var items = new ArrayList<ItemStack>();
            for (var drop : drops) {
                if (drop.level() != p.level() || drop.isRemoved() || drop.isAddedToLevel()
                        || drop.getItem().isEmpty() || !originals.add(drop)) continue;
                items.add(drop.getItem().copy());
            }
            if (items.isEmpty()) {
                NativeInteriorService.deathDrops(p, drops);
                return;
            }
            List<Receipt> receipts;
            try {
                receipts = load(p);
                receipts.add(new Receipt(UUID.randomUUID(), items));
                save(p, receipts);
            } catch (RuntimeException malformed) {
                LogUtils.getLogger().error("Interior death data unavailable; retaining native drops", malformed);
                NativeInteriorService.deathDrops(p, drops);
                return;
            }
            // All selected objects are still captured, never world entities. Remove
            // them before saving. A crash before save restores the prior player file;
            // a successful save contains both the post-death inventory and receipt.
            drops.removeIf(originals::contains);
            NativeInteriorService.deathDrops(p, drops);
            checkpoint(p);
        } finally {
            BUSY.remove(p);
        }
    }

    private static boolean checkpoint(ServerPlayer p) {
        try {
            BlackFoxPlayerCheckpoint.confirmPersisted(p, KEY);
            return true;
        } catch (IOException | RuntimeException error) {
            // Do not roll back only one side of an uncertain atomic replacement.
            // The live inventory and live receipt remain paired for the next save.
            LogUtils.getLogger().error("Interior death checkpoint not confirmed for {}", p.getUUID(), error);
            if (p.isAlive()) p.sendSystemMessage(Component.translatable("maid_weapon.message.interior.death_checkpoint"));
            return false;
        }
    }

    public static void hint(ServerPlayer p) {
        try {
            for (Receipt receipt : load(p)) {
                long count = receipt.items().stream().mapToLong(ItemStack::getCount).sum();
                p.sendSystemMessage(Component.translatable("maid_weapon.message.interior.death_hint", count)
                        .withStyle(s -> s.withColor(ChatFormatting.AQUA).withClickEvent(
                                new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/contractinterior reclaim " + receipt.id()))));
            }
        } catch (RuntimeException malformed) {
            LogUtils.getLogger().error("Invalid interior death receipts for {}", p.getUUID(), malformed);
        }
    }

    /** The command has no target player; only the caller's own live player record can be used. */
    public static boolean reclaim(ServerPlayer p, UUID id) {
        if (p.getServer() == null || !p.getServer().isSameThread() || !p.isAlive()
                || p.isSpectator() || p.containerMenu != p.inventoryMenu
                || p.getServer().getPlayerList().getPlayer(p.getUUID()) != p || !BUSY.add(p)) return false;
        try {
            var receipts = load(p);
            var receipt = receipts.stream().filter(r -> r.id().equals(id)).findFirst().orElse(null);
            if (receipt == null) return false;
            // Plan on copies: never let Inventory.add's creative behavior consume
            // the remainder or spill an unclaimed stack onto the ground.
            var inventory = p.getInventory();
            var slots = new ArrayList<ItemStack>();
            for (int i = 0; i < 36; i++) slots.add(inventory.getItem(i).copy());
            var remaining = insert(slots, receipt.items(), inventory.getMaxStackSize());
            long before = receipt.items().stream().mapToLong(ItemStack::getCount).sum();
            long after = remaining.stream().mapToLong(ItemStack::getCount).sum();
            if (before == after) {
                p.sendSystemMessage(Component.translatable("maid_weapon.message.interior.death_full"));
                return false;
            }
            int index = receipts.indexOf(receipt);
            if (remaining.isEmpty()) receipts.remove(index);
            else receipts.set(index, new Receipt(id, remaining));
            // Serialization may reject a third-party component: do it before any
            // live slot changes. No callback/saving boundary separates these writes.
            save(p, receipts);
            for (int i = 0; i < 36; i++) inventory.setItem(i, slots.get(i));
            inventory.setChanged();
            if (!checkpoint(p)) {
                // Do not let an unconfirmed delivery leave the player-data boundary
                // via a chest, another death, toss or another claim. Logout retries the
                // native save; an interrupted save can only restore one paired version.
                if (p.connection != null) p.connection.disconnect(Component.translatable("maid_weapon.message.interior.death_checkpoint"));
                return false;
            }
            p.containerMenu.broadcastChanges();
            p.sendSystemMessage(Component.translatable("maid_weapon.message.interior.death_claimed", before - after, after));
            if (after != 0) hint(p);
            return true;
        } catch (RuntimeException malformed) {
            LogUtils.getLogger().error("Interior reclaim failed for {}", p.getUUID(), malformed);
            return false;
        } finally {
            BUSY.remove(p);
        }
    }

    static List<ItemStack> insert(List<ItemStack> slots, List<ItemStack> items, int inventoryLimit) {
        var remaining = new ArrayList<ItemStack>();
        for (var original : items) {
            var stack = original.copy();
            for (int i = 0; i < slots.size() && !stack.isEmpty(); i++) {
                var present = slots.get(i);
                if (present.isEmpty() || !ItemStack.isSameItemSameComponents(present, stack)) continue;
                int amount = Math.min(stack.getCount(), Math.min(inventoryLimit, present.getMaxStackSize()) - present.getCount());
                if (amount > 0) { present.grow(amount); stack.shrink(amount); }
            }
            for (int i = 0; i < slots.size() && !stack.isEmpty(); i++) {
                if (!slots.get(i).isEmpty()) continue;
                int amount = Math.min(stack.getCount(), Math.min(inventoryLimit, stack.getMaxStackSize()));
                slots.set(i, stack.copyWithCount(amount));
                stack.shrink(amount);
            }
            if (!stack.isEmpty()) remaining.add(stack);
        }
        return remaining;
    }

    private NativeInteriorDeathRecovery() {}
}
