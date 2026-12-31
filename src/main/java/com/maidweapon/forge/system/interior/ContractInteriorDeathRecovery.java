package com.maidweapon.forge.system.interior;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.slf4j.Logger;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;

/**
 * Death escrow and inventory share one native player-file transaction. There is
 * no second global item ledger which could survive a rolled-back inventory.
 */
public final class ContractInteriorDeathRecovery {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String RECORDS = "MaidWeaponInteriorDeathClaims";
    private static final String CHECKPOINT = "Checkpoint";
    private static final String CLAIMS = "Claims";
    private static final String ITEMS = "Items";

    private static CompoundTag state(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(RECORDS);
    }

    private static void putState(Player player, CompoundTag state) {
        var data = player.getPersistentData();
        var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(RECORDS, state.copy());
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Called only after Forge has completed dispatching the native drops event. */
    public static void capture(ServerPlayer player, Collection<ItemEntity> drops) {
        if (!player.isDeadOrDying() || !ContractInteriorService.isInside(player)
                || drops.isEmpty() || player.getServer() == null || !player.getServer().isSameThread()) return;
        var items = new ListTag();
        Set<ItemEntity> captured = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ItemEntity drop : drops) {
            if (drop == null || drop.isRemoved() || drop.level() != player.level()
                    || player.serverLevel().getEntity(drop.getUUID()) != null
                    || drop.getItem().isEmpty() || captured.contains(drop)
                    || com.maidweapon.forge.system.deployment.ContractTransferSafetyService.isProjectionPhantom(drop.getItem())) continue;
            // Only serialize the existing native item entity's stack, including ForgeCaps.
            try {
                var item = drop.getItem().save(new CompoundTag());
                if (!item.equals(ItemStack.of(item.copy()).save(new CompoundTag()))) continue;
                captured.add(drop);
                items.add(item);
            } catch (RuntimeException invalidStack) {
                LOG.warn("[Contract Blade] Non-roundtrippable native drop left to vanilla", invalidStack);
            }
        }
        if (items.isEmpty()) return;
        var next = state(player).copy();
        var records = next.getCompound(CLAIMS);
        String id = UUID.randomUUID().toString();
        var record = new CompoundTag();
        record.putUUID("Owner", player.getUUID());
        record.putLong("Time", player.level().getGameTime());
        record.put(ITEMS, items);
        records.put(id, record);
        next.put(CLAIMS, records);
        next.putUUID(CHECKPOINT, UUID.randomUUID());
        // Remove exactly these entities from the spawn collection, before persisting
        // the only replacement authority. Do not discard a registered world entity.
        drops.removeIf(captured::contains);
        putState(player, next);
        if (!saveAndVerify(player))
            LOG.error("[Contract Blade] Interior death {} escrow retained in player state; save/readback pending", id);
    }

    public static void copy(Player oldPlayer, Player newPlayer) {
        if (!oldPlayer.getUUID().equals(newPlayer.getUUID())) return;
        var source = state(oldPlayer);
        if (!source.isEmpty()) putState(newPlayer, source);
    }

    public static void remind(ServerPlayer player) {
        var records = state(player).getCompound(CLAIMS);
        if (records.isEmpty()) return;
        for (String id : records.getAllKeys()) {
            var record = records.getCompound(id);
            if (!owns(player, record) || record.getList(ITEMS, Tag.TAG_COMPOUND).isEmpty()) continue;
            player.sendSystemMessage(Component.translatable("maid_weapon.interior.death.pending",
                    record.getList(ITEMS, Tag.TAG_COMPOUND).size(),
                    Component.translatable("maid_weapon.interior.death.button").withStyle(style -> style
                            .withColor(ChatFormatting.GREEN).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                    "/maidweapon claim-interior-death " + id)))));
        }
    }

    /** Physical carrier-loss recovery must not mistake an escrowed carrier for destruction. */
    public static Set<String> escrowedBindings(Player player) {
        var bindings = new java.util.HashSet<String>();
        var records = state(player).getCompound(CLAIMS);
        for (String id : records.getAllKeys()) {
            var record = records.getCompound(id);
            if (!record.hasUUID("Owner") || !player.getUUID().equals(record.getUUID("Owner"))) continue;
            for (Tag tag : record.getList(ITEMS, Tag.TAG_COMPOUND)) {
                try {
                    var stack = ItemStack.of(((CompoundTag) tag).copy());
                    if (stack.isEmpty()) continue;
                    for (var channel : com.maidweapon.forge.system.contract.ContractChannelStorage.channels(stack)) {
                        String binding = channel.getString("MaidBindingId");
                        if (!binding.isEmpty()) bindings.add(binding);
                    }
                } catch (RuntimeException unknownCodec) {
                    LOG.warn("[Contract Blade] Could not inspect an escrowed carrier binding", unknownCodec);
                }
            }
        }
        return bindings;
    }

    private static boolean owns(ServerPlayer player, CompoundTag record) {
        return record.hasUUID("Owner") && player.getUUID().equals(record.getUUID("Owner"));
    }

    public static int claim(ServerPlayer player, UUID id) {
        if (!player.isAlive() || player.isSpectator() || player.getServer() == null
                || !player.getServer().isSameThread()) return 0;
        var next = state(player).copy();
        var records = next.getCompound(CLAIMS);
        String key = id.toString();
        var record = records.getCompound(key);
        if (!owns(player, record)) return 0;
        // Do not spend an authority which has not yet been written and read back
        // with the player's actual inventory. Failed capture persistence can retry here.
        if (!saveAndVerify(player)) { hold(player); return 0; }
        var remaining = new ListTag();
        long moved = 0;
        for (Tag tag : record.getList(ITEMS, Tag.TAG_COMPOUND)) {
            var encoded = (CompoundTag) tag;
            var stack = ItemStack.of(encoded.copy());
            if (stack.isEmpty() || !encoded.equals(stack.save(new CompoundTag()))) {
                remaining.add(encoded.copy()); // unknown item/codec: preserve, don't mint a replacement
                continue;
            }
            int before = stack.getCount();
            insert(player, stack);
            moved += before - stack.getCount();
            if (!stack.isEmpty()) remaining.add(stack.save(new CompoundTag()));
        }
        if (moved == 0) {
            player.sendSystemMessage(Component.translatable("maid_weapon.interior.death.full"));
            return 0;
        }
        if (remaining.isEmpty()) records.remove(key);
        else record.put(ITEMS, remaining);
        next.put(CLAIMS, records);
        next.putUUID(CHECKPOINT, UUID.randomUUID());
        putState(player, next);
        player.getInventory().setChanged();
        // Single save contains both the reduced claim and its actual item delivery.
        // On uncertainty retain the coherent post-transaction memory state, never
        // re-add the old claim; a restart can load only one complete player version.
        if (!saveAndVerify(player)) { hold(player); return 0; }
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable(remaining.isEmpty()
                ? "maid_weapon.interior.death.complete" : "maid_weapon.interior.death.partial"));
        if (!remaining.isEmpty()) remind(player);
        return 1;
    }

    /** Only real main inventory slots; never drops overflow or overwrites armor. */
    static void insert(ServerPlayer player, ItemStack stack) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.items.size() && !stack.isEmpty(); i++) {
            var slot = inventory.items.get(i);
            if (slot.isEmpty() || !slot.isStackable() || !samePayload(slot, stack)) continue;
            int n = Math.min(stack.getCount(), Math.min(slot.getMaxStackSize(), inventory.getMaxStackSize()) - slot.getCount());
            if (n > 0) {
                slot.grow(n);
                stack.shrink(n);
            }
        }
        for (int i = 0; i < inventory.items.size() && !stack.isEmpty(); i++) {
            if (!inventory.items.get(i).isEmpty()) continue;
            int n = Math.min(stack.getCount(), Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize()));
            if (n <= 0) continue;
            inventory.setItem(i, stack.split(n));
        }
    }

    /** Count-independent exact comparison includes Forge capabilities. */
    private static boolean samePayload(ItemStack a, ItemStack b) {
        var x = a.save(new CompoundTag());
        var y = b.save(new CompoundTag());
        x.remove("Count"); y.remove("Count");
        return x.equals(y);
    }

    private static boolean saveAndVerify(ServerPlayer player) {
        try {
            var expected = state(player).copy();
            var inventory = player.getInventory().save(new ListTag());
            var field = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(
                    net.minecraft.server.players.PlayerList.class, "f_11204_");
            ((PlayerDataStorage) field.get(player.getServer().getPlayerList())).save(player);
            var saved = NbtIo.readCompressed(player.getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR)
                    .resolve(player.getStringUUID() + ".dat").toFile());
            return expected.equals(saved.getCompound("ForgeData").getCompound(Player.PERSISTED_NBT_TAG)
                    .getCompound(RECORDS)) && inventory.equals(saved.getList("Inventory", Tag.TAG_COMPOUND));
        } catch (ReflectiveOperationException | java.io.IOException | RuntimeException failure) {
            LOG.warn("[Contract Blade] Interior death player checkpoint could not be verified", failure);
            return false;
        }
    }

    private static void hold(ServerPlayer player) {
        LOG.error("[Contract Blade] Unverified interior death claim save for {}; coherent state retained", player.getUUID());
        var message = Component.translatable("maid_weapon.interior.death.unsafe");
        player.sendSystemMessage(message);
        if (!(player instanceof net.minecraftforge.common.util.FakePlayer) && player.connection != null)
            player.connection.disconnect(message);
    }

    private ContractInteriorDeathRecovery() {}
}
