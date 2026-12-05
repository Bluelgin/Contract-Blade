package com.maidweapon.port.fox.challenge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client-only renderers for the native Black Fox arena, never loaded by the dedicated server. */
@EventBusSubscriber(modid = "maid_weapon", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BlackFoxTrialClientRenderers {
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        if (!com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded()) return;
        event.registerEntityRenderer(BlackFoxBossCompat.BOSS.get(), BlackFoxBossRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.CORE.get(), BlackFoxCoreRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.SWORD_CORE_VISUAL.get(), BlackFoxSwordCoreRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.HUNTER.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.MINOR.get(), BlackFoxMinorCutRenderer::new);
    }

    private BlackFoxTrialClientRenderers() { }
}
