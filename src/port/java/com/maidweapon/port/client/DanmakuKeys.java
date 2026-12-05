package com.maidweapon.port.client;

import com.maidweapon.port.ContractBladeMod;
import com.maidweapon.port.network.NativeDanmakuNetwork;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;

/** Tap to cast, hold six client ticks to open a selection wheel; no spell fires on release from wheel. */
@EventBusSubscriber(modid = ContractBladeMod.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class DanmakuKeys {
    public static final KeyMapping CAST = new KeyMapping("key.maid_weapon.danmaku",
            InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "key.categories.maid_weapon");
    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) { event.register(CAST); }

    @EventBusSubscriber(modid = ContractBladeMod.ID, value = Dist.CLIENT)
    public static final class Input {
        private static final DanmakuPressGesture GESTURE = new DanmakuPressGesture();

        @SubscribeEvent public static void handleTick(ClientTickEvent.Post event) {
            Minecraft client = Minecraft.getInstance();
            boolean clicked = false;
            while (CAST.consumeClick()) clicked = true;
            if (client.screen != null || !DanmakuClientState.available()) { GESTURE.reset(); return; }
            switch (GESTURE.sample(CAST.isDown(), clicked)) {
                case CAST -> PacketDistributor.sendToServer(new NativeDanmakuNetwork.Intent(DanmakuClientState.selected().ordinal()));
                case OPEN_WHEEL -> client.setScreen(new DanmakuWheelScreen());
                default -> { }
            }
        }

        /**
         * Air attacks do not generate a vanilla server-side AttackEntityEvent.
         * The packet contains no target or damage and is always authenticated by the server.
         */
        @SubscribeEvent public static void emptyAirAttack(PlayerInteractEvent.LeftClickEmpty event) {
            Minecraft client = Minecraft.getInstance();
            if (client.screen == null && event.getEntity() == client.player
                    && DanmakuClientState.autoAvailable()) PacketDistributor.sendToServer(new NativeDanmakuNetwork.Intent(4));
        }

        /** Pick-block stays vanilla unless this exact rebindable talisman key is active. */
        @SubscribeEvent public static void blockVanillaPick(InputEvent.InteractionKeyMappingTriggered event) {
            if (!DanmakuClientState.available()) return;
            Minecraft client = Minecraft.getInstance();
            if (client.screen != null) return;
            if (CAST.getKey().equals(event.getKeyMapping().getKey())) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        }
    }
    private DanmakuKeys() { }
}
