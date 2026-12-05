package com.maidweapon.port.fox.challenge;

import com.mojang.blaze3d.vertex.PoseStack;
import mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Use the native blade and sheath OBJ groups at the original animated locators. */
final class BlackFoxBladeRenderer {
    private static final ResourceLocation MODEL = ResourceLocation.parse("slashblade:model/blade.obj");
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("slashblade:model/blade.png");

    static void render(ItemStack blade, boolean sheath, PoseStack pose, MultiBufferSource buffers, int light) {
        var state = BladeStateAccess.of(blade).orElse(null);
        if (state == null) return;
        var model = BladeModelManager.getInstance().getModel(state.getModel().orElse(MODEL));
        var texture = state.getTexture().orElse(TEXTURE);
        var part = sheath ? "sheath" : state.isBroken() ? "blade_damaged" : "blade";
        BladeRenderState.renderOverrided(blade,model,part,texture,pose,buffers,light);
        BladeRenderState.renderOverridedLuminous(blade,model,part+"_luminous",texture,pose,buffers,light);
    }

    private BlackFoxBladeRenderer() { }
}
