package com.maidweapon.port.client.voice;

import com.maidweapon.port.config.ContractVoiceClientConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Actual cursor transitions AFTER vanilla inventory clicks.
 *
 * No polling/stack scanning, packets or NBT mutation. Runs only for the player's
 * ordinary inventory; excludes JEI, creative cloning and shift-click transfers.
 */
@EventBusSubscriber(modid = "maid_weapon", value = Dist.CLIENT)
public final class ContractInventoryVoiceEvents {
    private static final InventoryVoiceGesturePolicy POLICY = new InventoryVoiceGesturePolicy();
    private static Screen currentScreen;

    @SubscribeEvent
    public static void pressed(ScreenEvent.MouseButtonPressed.Post event) {
        observe(event.getScreen());
    }

    @SubscribeEvent
    public static void released(ScreenEvent.MouseButtonReleased.Post event) {
        observe(event.getScreen());
    }

    private static void observe(Screen screen) {
        var mc = Minecraft.getInstance();
        if (!(screen instanceof InventoryScreen inventory) || mc.player == null
                || mc.level == null || !ModList.get().isLoaded("touhou_little_maid")) return;
        if (currentScreen != screen) {
            POLICY.resetGesture();
            currentScreen = screen;
        }
        String binding = authorizedBinding(inventory.getMenu().getCarried(), mc);
        var result = POLICY.observe(binding, Util.getMillis(),
                java.util.concurrent.ThreadLocalRandom.current().nextDouble(),
                new InventoryVoiceGesturePolicy.Chances(
                    ContractVoiceClientConfig.GREETING_CHANCE.get(),
                    ContractVoiceClientConfig.CURIOUS_CHANCE.get(),
                    ContractVoiceClientConfig.PLAYFUL_CHANCE.get()));
        if (result != InventoryVoiceGesturePolicy.Response.NONE
                && ContractVoiceClientConfig.ENABLED.get()
                && ContractVoiceClientConfig.VOLUME.get() > 0)
            TlmPecoVoiceBridge.play(result);
    }

    private static String authorizedBinding(ItemStack stack, Minecraft mc) {
        if (stack.isEmpty() || !com.maidweapon.port.item.NativeCarriers.formalWeapon(stack)
                || com.maidweapon.port.projection.NativeProjection.isCopy(stack)) return null;
        var ref = com.maidweapon.port.storage.NativeChannelService.displayReference(stack);
        return ref!=null && ref.owner().equals(mc.player.getUUID()) ? ref.binding().toString() : null;
    }

    @SubscribeEvent
    public static void closed(ScreenEvent.Closing event) {
        POLICY.resetGesture();
        currentScreen = null;
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        POLICY.resetSession();
        currentScreen = null;
        if (ModList.get().isLoaded("touhou_little_maid"))
            TlmPecoVoiceBridge.stop();
    }

    private ContractInventoryVoiceEvents() {}
}
