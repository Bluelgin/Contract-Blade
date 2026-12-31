package com.maidweapon.port.fox.challenge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Original Forge phase/core silhouette drawn with the pinned SlashBlade OBJ and material. */
final class BlackFoxJudgementRenderer {
    private static final ResourceLocation MODEL = ResourceLocation.parse("slashblade:model/util/slashdim.obj");
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("slashblade:model/util/slashdim.png");

    static void draw(PoseStack stack, MultiBufferSource buffers, float age, boolean shell) {
        stack.pushPose();
        try {
            var model = BladeModelManager.getInstance().getModel(MODEL);
            stack.scale(.01f,.01f,.01f);
            stack.mulPose(Axis.YP.rotationDegrees(age*4));
            BladeRenderState.setCol(shell ? 0x30632892 : 0xFFCE82FF);
            BladeRenderState.renderOverridedReverseLuminous(ItemStack.EMPTY,model,"base",TEXTURE,
                    stack,buffers,LightTexture.FULL_BRIGHT);
            for (int i=0;i<3;i++) {
                stack.pushPose();
                try {
                    stack.mulPose(Axis.XP.rotationDegrees(i*60));
                    stack.mulPose(Axis.ZP.rotationDegrees(age*9+i*120));
                    BladeRenderState.setCol(shell ? 0x709B46D1 : 0xFFD8A1FF);
                    BladeRenderState.renderOverridedColorWrite(ItemStack.EMPTY,model,"wind",TEXTURE,
                            stack,buffers,LightTexture.FULL_BRIGHT);
                } finally { stack.popPose(); }
            }
        } finally {
            BladeRenderState.resetCol();
            stack.popPose();
        }
    }

    private BlackFoxJudgementRenderer() { }
}
