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

/** Depth-aware drifting ground fog and a brief directional impact lens, before combat warnings. */
final class BlackFoxShadowLens {
    private static final ResourceLocation WEAVE=ResourceLocation.parse("maid_weapon:textures/fx/black_fox_void_weave.png");
    private static final ResourceLocation FIRMAMENT=ResourceLocation.parse("maid_weapon:textures/fx/black_fox_ink_firmament.png");
    private static final ResourceLocation INK=ResourceLocation.parse("maid_weapon:textures/fx/black_fox_ink_impact.png");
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
    static void draw(Matrix4f projection,Vec3 center,double yaw,float time,Vec3 cameraLocal,
                     float fog,float clock,long basin,long impulse,BlackFoxSkyBeat sky,
                     BlackFoxCollapseBeat collapse,BlackFoxHuntMotion hunt,BlackFoxDomainBeat domain,
                     BlackFoxMindBeat mind,Vec3 inkOrigin,Vec3 tideOrigin,Vec3 body,double bodyYaw,
                     BlackFoxPossessionBeat possession,BlackFoxPossessionBeat.Flood flood) {
        if (shader==null || failed) return;
        var mc=Minecraft.getInstance();
        float distortion=mc.options.screenEffectScale().get().floatValue();
        float strength=collapse.age()>-59 || time<0 || time>=32 ? 0
                : (float)Math.pow(1-time/32f,1.2)*distortion;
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
            shader.setSampler("Weave",mc.getTextureManager().getTexture(WEAVE).getId());
            shader.setSampler("Firmament",mc.getTextureManager().getTexture(FIRMAMENT).getId());
            shader.safeGetUniform("SkyBeat").set(sky.open(),sky.press(),sky.inkWake());
            if(mind.mark()>.002f) shader.setSampler("InkBrush",mc.getTextureManager().getTexture(INK).getId());
            shader.safeGetUniform("Collapse").set(collapse.brace(),collapse.cut(),collapse.wake(),collapse.age());
            shader.safeGetUniform("Possession").set(possession==null?0:possession.draw(),
                    possession==null?0:possession.intake(),possession==null?0:possession.settle());
            shader.safeGetUniform("Flood").set(flood==null ? 0 : flood.front(),flood==null ? 0 : flood.cover(),
                    flood==null ? 0 : flood.crest(),flood==null ? 0 : flood.sink());
            shader.safeGetUniform("TideOrigin").set((float)tideOrigin.x,(float)tideOrigin.y,(float)tideOrigin.z);
            shader.safeGetUniform("BodyAt").set((float)body.x,(float)body.y,(float)body.z);
            shader.safeGetUniform("BodyRight").set((float)Math.cos(bodyYaw),(float)Math.sin(bodyYaw));
            shader.safeGetUniform("HuntOrigin").set(
                    (float)inkOrigin.x,(float)inkOrigin.y,(float)inkOrigin.z);
            shader.safeGetUniform("HuntField").set(
                    hunt.field() ? hunt.age() : -20,hunt.head(),hunt.gather(),hunt.pressure());
            shader.safeGetUniform("DomainTide").set(domain.reach(),domain.pull(),domain.strike(),domain.settled());
            shader.safeGetUniform("DomainFill").set(domain.fill());
            shader.safeGetUniform("Mind").set(mind.world(),mind.mark(),mind.restored());
            shader.safeGetUniform("CameraLocal").set((float)cameraLocal.x,(float)cameraLocal.y,(float)cameraLocal.z);
            shader.safeGetUniform("Fog").set(fog);
            shader.safeGetUniform("Distortion").set(distortion);
            shader.safeGetUniform("BasinSeed").set((float)BlackFoxInkVariation.grain(basin,80),
                    (float)BlackFoxInkVariation.grain(basin,81));
            shader.safeGetUniform("ImpulseSeed").set((float)BlackFoxInkVariation.grain(impulse,80),
                    (float)BlackFoxInkVariation.grain(impulse,81));
            shader.safeGetUniform("Clock").set(clock);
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
