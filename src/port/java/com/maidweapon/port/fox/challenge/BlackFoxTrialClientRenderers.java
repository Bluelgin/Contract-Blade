package com.maidweapon.port.fox.challenge;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Readable dev-only encounter placeholders; the original model, animations and effects are not yet ported. */
@EventBusSubscriber(modid = "maid_weapon", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BlackFoxTrialClientRenderers {
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        if (!com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded()) return;
        event.registerEntityRenderer(BlackFoxBossCompat.BOSS.get(), BossPreview::new);
        event.registerEntityRenderer(BlackFoxBossCompat.CORE.get(), context ->
                new MarkerPreview<>(context, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 1.2f));
        event.registerEntityRenderer(BlackFoxBossCompat.HUNTER.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(BlackFoxBossCompat.MINOR.get(), context ->
                new MarkerPreview<>(context, Blocks.AMETHYST_BLOCK.defaultBlockState(), .25f));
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

    private static final class MarkerPreview<T extends Entity> extends EntityRenderer<T> {
        private final net.minecraft.client.renderer.block.BlockRenderDispatcher blocks;
        private final BlockState state;
        private final float size;

        MarkerPreview(EntityRendererProvider.Context context, BlockState state, float size) {
            super(context);
            this.blocks = context.getBlockRenderDispatcher();
            this.state = state;
            this.size = size;
        }

        @Override
        public void render(T entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.scale(size, size, size);
            pose.translate(-.5, 0, -.5);
            blocks.renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(entity, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) { return TextureAtlas.LOCATION_BLOCKS; }
    }

    private BlackFoxTrialClientRenderers() { }
}
