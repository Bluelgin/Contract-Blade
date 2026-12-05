package com.maidweapon.port.fox.challenge;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client-only visuals; the Boss body is still a temporary model. */
@EventBusSubscriber(modid = "maid_weapon", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BlackFoxTrialClientRenderers {
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        if (!com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded()) return;
        event.registerEntityRenderer(BlackFoxBossCompat.BOSS.get(), BossPreview::new);
        event.registerEntityRenderer(BlackFoxBossCompat.CORE.get(), BlackFoxCoreRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.HUNTER.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.MINOR.get(), BlackFoxMinorCutRenderer::new);
    }

    private static final class BossPreview extends MobRenderer<BlackFoxBossEntity, HumanoidModel<BlackFoxBossEntity>> {
        private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace(
                "textures/entity/player/wide/steve.png");

        BossPreview(EntityRendererProvider.Context context) {
            super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), .35f);
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        }

        @Override
        public ResourceLocation getTextureLocation(BlackFoxBossEntity boss) { return TEXTURE; }
    }

    private BlackFoxTrialClientRenderers() { }
}
