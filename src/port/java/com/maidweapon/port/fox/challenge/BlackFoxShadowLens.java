package com.maidweapon.port.fox.challenge;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Brief depth-aware lens around the physical jaw, rather than a screen-wide blackout or shake. */
final class BlackFoxShadowLens {
    private static ShaderInstance shader;
    private static TextureTarget copy;
    private static boolean failed;

    static void load(RegisterShadersEvent event) {
        shader=null; failed=false;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("maid_weapon:black_fox_shadow_lens"),
                    DefaultVertexFormat.POSITION_TEX),value->shader=value);
        } catch(java.io.IOException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Black Fox optional impact lens unavailable",error);
        }
    }
    static void draw(Matrix4f projection,Vec3 center, double yaw, float time) {
        if (shader==null || failed || time<0 || time>=14) return;
        var mc=Minecraft.getInstance();
        float strength=(float)Math.pow(1-time/14f,2)*mc.options.screenEffectScale().get().floatValue();
        if (strength<.005) return;
        var fb=mc.getMainRenderTarget();
        if (fb.viewWidth<1 || fb.viewHeight<1) return;
        var previous=RenderSystem.getShader();
        try {
            if(copy==null) copy=new TextureTarget(fb.viewWidth,fb.viewHeight,true,Minecraft.ON_OSX);
            else if(copy.viewWidth!=fb.viewWidth || copy.viewHeight!=fb.viewHeight)
                copy.resize(fb.viewWidth,fb.viewHeight,Minecraft.ON_OSX);
            if(fb.isStencilEnabled()&&!copy.isStencilEnabled()) copy.enableStencil();
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,fb.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,copy.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0,0,fb.viewWidth,fb.viewHeight,0,0,fb.viewWidth,fb.viewHeight,
                    GL11.GL_COLOR_BUFFER_BIT|GL11.GL_DEPTH_BUFFER_BIT,GL11.GL_NEAREST);
            fb.bindWrite(false);
            shader.setSampler("Scene",copy.getColorTextureId());
            shader.setSampler("SceneDepth",copy.getDepthTextureId());
            shader.safeGetUniform("InverseViewProj").set(new Matrix4f(projection).invert());
            shader.safeGetUniform("Center").set((float)center.x,(float)center.y,(float)center.z);
            shader.safeGetUniform("Normal").set((float)-Math.sin(yaw),0,(float)Math.cos(yaw));
            shader.safeGetUniform("Strength").set(strength);
            shader.safeGetUniform("Beat").set(time);
            RenderSystem.disableCull(); RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
            RenderSystem.disableBlend(); RenderSystem.setShader(()->shader);
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            b.addVertex(-1,-1,0).setUv(0,0); b.addVertex(1,-1,0).setUv(1,0);
            b.addVertex(1,1,0).setUv(1,1); b.addVertex(-1,1,0).setUv(0,1);
            BufferUploader.drawWithShader(b.buildOrThrow());
        } catch(RuntimeException error) {
            failed=true;
            com.mojang.logging.LogUtils.getLogger().warn("Black Fox impact lens disabled; world effect stays visible",error);
        } finally {
            fb.bindWrite(false);
            if(previous!=null) RenderSystem.setShader(()->previous);
            RenderSystem.enableCull();RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();RenderSystem.disableBlend();
        }
    }
    private BlackFoxShadowLens() { }
}
