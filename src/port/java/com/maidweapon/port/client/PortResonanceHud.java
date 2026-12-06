package com.maidweapon.port.client;

import com.maidweapon.port.ContractBladeMod;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.network.PortStatusNetwork;
import com.maidweapon.port.storage.NativeChannelService;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

/** Forge's food-bar presentation over NeoForge's server-confirmed balances. */
@EventBusSubscriber(modid=ContractBladeMod.ID,value=Dist.CLIENT)
public final class PortResonanceHud {
    private static int ticks;

    @EventBusSubscriber(modid=ContractBladeMod.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Layers {
        @SubscribeEvent public static void register(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.FOOD_LEVEL,
                ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID, "contract_resonance"),
                PortResonanceHud::render);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.getConnection() == null) return;
        var oath = PortStatusNetwork.oathView(p);
        if (++ticks % 10 == 0 && (ownedTicket(p, p.getMainHandItem()) != null
                || ownedTicket(p, p.getOffhandItem()) != null || (oath != null && oath.visual().burning()))) {
            PacketDistributor.sendToServer(new PortStatusNetwork.Request());
        }
    }

    private static UUID ownedTicket(Player p, net.minecraft.world.item.ItemStack stack) {
        var ref = NativeChannelService.displayReference(stack);
        return ref != null && p.getUUID().equals(ref.owner()) ? ref.ticket() : null;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.options.hideGui || !MaidWeaponConfig.SHOW_RESONANCE_HUD.get()) return;
        var oath = PortStatusNetwork.oathView(p);
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float ash = oath == null ? 0 : oath.ash(p.level().getGameTime(), partial);
        boolean burning = oath != null && oath.visual().burning();
        int current, maximum;
        if (burning || ash > 0) {
            current = oath.visual().current();
            maximum = oath.visual().maximum();
        } else {
            var status = PortStatusNetwork.cached(p);
            if (status == null || !status.authorized()
                    || (!status.ticket().equals(ownedTicket(p, p.getMainHandItem()))
                        && !status.ticket().equals(ownedTicket(p, p.getOffhandItem())))) return;
            current = status.current();
            maximum = status.maximum();
        }

        int width = 81;
        float ratio = current / (float) maximum;
        int filled = Math.round(width * ratio);
        int x = g.guiWidth() / 2 + 10;
        int y = g.guiHeight() - 59 - MaidWeaponConfig.RESONANCE_HUD_OFFSET_Y.get();
        g.fill(x - 1, y - 1, x + width + 1, y + 10, 0xCC10152B);
        g.fill(x, y, x + width, y + 9, 0xFF293051);
        if (burning || ash > 0) {
            renderBurn(g, x, y, width, filled, ratio, (float) (p.level().getGameTime() % 120000) + partial, burning, ash);
        } else if (filled > 0) {
            g.fill(x, y, x + filled, y + 9, 0xFF7165D8);
            g.fill(x, y, x + filled, y + 2, 0xFFA9E7FF);
        }
        g.drawCenteredString(mc.font, Component.translatable("maid_weapon.hud.resonance", current, maximum),
            x + width / 2, y + 1, 0xFFFFFFFF);
    }

    private static void renderBurn(GuiGraphics g, int x, int y, int width, int filled, float ratio,
                                   float time, boolean burning, float ash) {
        if (!burning) {
            // First collapse the last ember, then let a sparse ash trail drift away.
            if (ash > .73f) {
                float collapse = (ash - .73f) / .27f;
                int ember = Math.max(1, Math.round(6 * collapse));
                g.fillGradient(x, y - Math.round(3 * collapse), x + ember, y + 9,
                        0xCCFFCE63, 0x88BA3027);
            }
            int alpha = Math.round(150 * ash) << 24;
            g.fill(x, y + 8, x + Math.round(width * ash), y + 9, alpha | 0x675D57);
            for (int i = 0; i < 9; i++) {
                int px = x + i * 9 + (int) (Math.sin(i + time * .2) * 2);
                int py = y - (int) ((1 - ash) * (8 + i % 4 * 3));
                g.fill(px, py, px + 1, py + 1, alpha | 0xB4A99F);
            }
            return;
        }
        g.fillGradient(x, y, x + filled, y + 9, 0xFFFFD06B, 0xFFC52E27);
        boolean weak = ratio < .25f;
        for (int i = 0; i < filled; i += 3) {
            float wave = (float) Math.sin(time * .45 + i * 1.7);
            int h = Math.max(1, Math.round((weak ? 2 : 4) + wave * (weak ? 1 : 2)));
            if (!weak || Math.sin(time * .7 + i) > -.3)
                g.fillGradient(x + i, y - h, x + i + 2, y + 1, 0x30FF7733, 0xEEFFCE63);
        }
        for (int i = 0; i < 5 && filled > 0; i++) {
            float phase = (time * .035f + i * .23f) % 1;
            int px = x + Math.floorMod(i * 17 + (int) (Math.sin(time * .1 + i) * 3), filled);
            int py = y - (int) (phase * 12);
            int a = (int) ((1 - phase) * (weak ? 100 : 210));
            g.fill(px, py, px + 1, py + 1, (a << 24) | 0xFFC56B);
        }
    }
    private PortResonanceHud() {}
}
