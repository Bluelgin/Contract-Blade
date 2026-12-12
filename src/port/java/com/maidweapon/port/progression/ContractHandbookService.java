package com.maidweapon.port.progression;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Craft-earned tutorial receipt, independent of the maid's personal interior letter. */
@EventBusSubscriber(modid = "maid_weapon")
public final class ContractHandbookService {
    private static final String RECEIVED = "ContractBladeHandbookReceived";
    private static final String PENDING = "ContractBladeHandbookPending";
    private static final ResourceLocation BOOK = ResourceLocation.parse("maid_weapon:contract_fragments");
    private static final ResourceLocation ALTAR_CRAFT = ResourceLocation.parse("maid_weapon:tutorial_altar_crafted");

    @SubscribeEvent
    public static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (isHandbook(event.getCrafting())) {
            receipt(player).putBoolean(RECEIVED, true);
            receipt(player).remove(PENDING);
            return;
        }
        var itemId = BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem());
        if (!event.getCrafting().isEmpty() && itemId != null
                && "maid_weapon".equals(itemId.getNamespace())) earned(player);
    }

    @SubscribeEvent
    public static void altarCrafted(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && ALTAR_CRAFT.equals(event.getAdvancement().id())) earned(player);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.tickCount % 20 == 0 && receipt(player).getBoolean(PENDING)) deliver(player);
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        // Keep only our receipt across respawn; never replace another mod's persisted data.
        CompoundTag old = receipt(event.getOriginal());
        CompoundTag current = receipt(event.getEntity());
        if (old.getBoolean(RECEIVED)) current.putBoolean(RECEIVED, true);
        if (old.getBoolean(PENDING) && !current.getBoolean(RECEIVED)) current.putBoolean(PENDING, true);
    }

    static void earned(ServerPlayer player) {
        if (receipt(player).getBoolean(RECEIVED)) return;
        // Patchouli is optional. Never create an unregistered or unusable guide item.
        if (createBook().isEmpty()) return;
        receipt(player).putBoolean(PENDING, true);
        deliver(player);
    }

    private static void deliver(ServerPlayer player) {
        CompoundTag state = receipt(player);
        if (state.getBoolean(RECEIVED)) { state.remove(PENDING); return; }
        for (int i=0; i<player.getInventory().getContainerSize(); i++) {
            if (isHandbook(player.getInventory().getItem(i))) {
                state.putBoolean(RECEIVED,true);
                state.remove(PENDING);
                return;
            }
        }
        ItemStack book = createBook();
        if (book.isEmpty() || !player.getInventory().add(book)) return;
        state.putBoolean(RECEIVED, true);
        state.remove(PENDING);
        player.displayClientMessage(Component.translatable("maid_weapon.message.handbook_received"), false);
    }

    private static final ResourceLocation GUIDE = ResourceLocation.parse("patchouli:guide_book");
    private static final ResourceLocation KEY = ResourceLocation.parse("patchouli:book");

    // Resolve only when present. An installation without Patchouli never links its classes.
    @SuppressWarnings("unchecked")
    private static DataComponentType<ResourceLocation> bookKey() {
        return (DataComponentType<ResourceLocation>) BuiltInRegistries.DATA_COMPONENT_TYPE.get(KEY);
    }

    static ItemStack createBook() {
        var item = BuiltInRegistries.ITEM.get(GUIDE);
        var key = bookKey();
        if (item == null || item == Items.AIR || key == null) return ItemStack.EMPTY;
        ItemStack book = new ItemStack(item);
        book.set(key, BOOK);
        return book;
    }

    static boolean isHandbook(ItemStack stack) {
        if (stack.isEmpty() || !GUIDE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return false;
        var key = bookKey();
        return key != null && BOOK.equals(stack.get(key));
    }

    private static CompoundTag receipt(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, net.minecraft.nbt.Tag.TAG_COMPOUND))
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    private ContractHandbookService() { }
}
