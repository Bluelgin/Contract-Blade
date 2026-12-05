package com.maidweapon.port.fox.challenge;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

/** One persistent visual plus four orbiting space apertures; no per-frame entities or textures. */
final class BlackFoxSwordCoreRenderer extends EntityRenderer<BlackFoxSwordCoreVisualEntity> {
    BlackFoxSwordCoreRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(BlackFoxSwordCoreVisualEntity entity) { return ResourceLocation.parse("slashblade:model/util/slashdim.png"); }
    @Override public void render(BlackFoxSwordCoreVisualEntity entity, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float age = entity.age(partial);
        stack.pushPose();
        float scale = Math.min(1, age / 12) * Math.max(.05f, Math.min(1, (BlackFoxSwordCoreTimeline.DURATION - age) / 8));
        stack.scale(scale, scale, scale);
        BlackFoxJudgementRenderer.draw(stack, buffers, age, false);
        stack.pushPose(); stack.scale(10, .9f, 10); BlackFoxJudgementRenderer.draw(stack, buffers, age, true); stack.popPose();
        for (int aperture = 0; aperture < 4; aperture++) {
            double angle = age * (entity.combo() ? .06 : .025) + aperture * Math.PI / 2;
            stack.pushPose(); stack.translate(Math.cos(angle) * 2.4, 0, Math.sin(angle) * 2.4); stack.scale(.75f, .75f, .75f);
            BlackFoxJudgementRenderer.draw(stack, buffers, age + aperture * 6, false); stack.popPose();
        }
        if (entity.sync()) {
            stack.pushPose(); stack.scale(2.2f,.3f,2.2f);
            BlackFoxJudgementRenderer.draw(stack,buffers,age*2,true); stack.popPose();
        }
        stack.popPose(); super.render(entity, yaw, partial, stack, buffers, light);
    }
}
