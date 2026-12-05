package com.maidweapon.port.client;

import static com.maidweapon.port.network.BlackFoxRitualNetwork.PREVIEW;
import static com.maidweapon.port.network.BlackFoxRitualNetwork.receipt;

import com.maidweapon.port.ContractBladeMod;
import com.maidweapon.port.fox.challenge.BlackFoxWorldRift;
import static com.maidweapon.port.fox.challenge.BlackFoxRitualTiming.TICK_NANOS;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Local post-processing on a copied frame. The rift is ray-tested in actual camera-relative world coordinates. */
@EventBusSubscriber(modid=ContractBladeMod.ID,value=Dist.CLIENT)
public final class BlackFoxRiftRefraction {
    private static ShaderInstance program;
    private static TextureTarget scene;
    private static long last;
    private static long lastRender;
    private static net.minecraft.client.multiplayer.ClientLevel renderedLevel;
    private static float darkness;
    private static BlackFoxWorldRift gate;
    private static boolean rendered, failed;
    private static boolean gathering, traced, stabilized;
    private static int soundedBurst;
    private static long visualAge=-1;
    private static int lastReportedAge=-1;
    private static final ResourceLocation INTERIOR = ResourceLocation.parse("maid_weapon:textures/fx/black_fox_void_weave.png");
    static BlackFoxRiftBeat.Frame beat = BlackFoxRiftBeat.at(-1);
    static Vector4f fallbackCenter;

    @EventBusSubscriber(modid=ContractBladeMod.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        @SubscribeEvent public static void register(RegisterShadersEvent event) {
            program=null; failed=false;
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.parse("maid_weapon:black_fox_refraction"),DefaultVertexFormat.POSITION_TEX),
                        shader -> {
                            program=shader;
                            com.mojang.logging.LogUtils.getLogger().info("Black Fox world-space refraction shader loaded");
                        });
            } catch(IOException | RuntimeException problem) {
                failed=true;
                com.mojang.logging.LogUtils.getLogger().warn("Black Fox refraction unavailable; using simple rendering",problem);
            }
        }
    }

    @SubscribeEvent public static void frame(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        rendered=false;
        var mc=Minecraft.getInstance();
        if (mc.player==null) return;
        if (renderedLevel!=mc.level) {
            renderedLevel=mc.level; gate=null; darkness=0; last=0; fallbackCenter=null; resetBeat();
        }
        long now=System.nanoTime();
        var value=receipt(mc.player);
        float target=0;
        boolean clockActive=false;
        if (value!=null && value.view().phase()==PREVIEW && value.dimension().equals(mc.level.dimension()) && now-value.received()<850_000_000L) {
            if (!value.view().rift().equals(gate)) { gate=value.view().rift(); resetBeat(); }
            target=value.view().edge()/100f;
            int age=value.view().age();
            if (age>=0) {
                // Leaving then returning quickly can restart the same world anchor before the matte has faded.
                if (BlackFoxRiftBeat.restarted(age,lastReportedAge)) resetBeat();
                lastReportedAge=age;
                long interp=Math.clamp(now-value.received(),0L,3*TICK_NANOS);
                // Geometry can breathe between samples; only the server's settled state admits entry.
                visualAge=Math.max(visualAge,Math.min(BlackFoxRiftBeat.STABLE,age*TICK_NANOS+interp));
                clockActive=true;
            }
        } else if (value!=null && value.view().phase()!=PREVIEW && value.view().phase()!=0) {
            darkness=0; resetBeat();
            return; // The actual dimension transfer has its own shortened opaque cover.
        }
        beat=BlackFoxRiftBeat.at(visualAge);
        if (clockActive) target *= .18f+.82f*beat.gather();
        else if (visualAge<0) target *= .18f;
        float dt=last==0?.016f:Math.clamp((now-last)/1_000_000_000f,0f,.10f);
        last=now;
        darkness += (target-darkness)*(1-(float)Math.exp(-dt*(target<darkness?7.0:5.2)));
        if (darkness<.006f || gate==null) { fallbackCenter=null; resetBeat(); return; }
        var camera=event.getCamera().getPosition();
        var origin=gate.base().add(0,BlackFoxWorldRift.HEIGHT*.5,0).subtract(camera);
        var right=gate.across();
        var normal=gate.normal();
        var vp=new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        var center=vp.transform(new Vector4f((float)origin.x,(float)origin.y,(float)origin.z,1));
        fallbackCenter=center.w>.05f?center.div(center.w):null;
        if (clockActive && !gathering) {
            gathering=true;
            cue(mc,net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT,.56f,.23f,"GATHER");
        }
        if (clockActive && visualAge>=BlackFoxRiftBeat.GATHER && !traced) {
            traced=true;
            cue(mc,net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_HIT,.63f,.21f,"TRACE");
        }
        if (clockActive && beat.burst()>soundedBurst) {
            soundedBurst=beat.burst();
            // A packet/render stall does not play a stack of missed shocks on the next frame.
            if (beat.impulse()>0) {
                cue(mc,net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP,
                        .84f-.085f*soundedBurst,.38f+.055f*soundedBurst,"BURST_"+soundedBurst);
                cue(mc,net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),.68f-.07f*soundedBurst,
                        .10f+.045f*soundedBurst,null);
            } else if (Boolean.getBoolean("contractblade.voidRitualVerify")) {
                com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_RIFT_BEAT BURST_{}",soundedBurst);
            }
        }
        if (clockActive && value.view().age()*TICK_NANOS>=BlackFoxRiftBeat.STABLE && !stabilized) {
            stabilized=true;
            cue(mc,net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,.47f,.19f,"STABLE");
        }
        if (program==null || failed) return;
        var main=mc.getMainRenderTarget();
        if (main.viewWidth<1 || main.viewHeight<1) return;
        var old=RenderSystem.getShader();
        try {
            if (scene==null) scene=new TextureTarget(main.viewWidth,main.viewHeight,true,Minecraft.ON_OSX);
            else if (scene.viewWidth!=main.viewWidth || scene.viewHeight!=main.viewHeight)
                scene.resize(main.viewWidth,main.viewHeight,Minecraft.ON_OSX);
            if (main.isStencilEnabled() && !scene.isStencilEnabled()) scene.enableStencil();
            // Never sample the same texture as the framebuffer being drawn. Both copies stay on the GPU.
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,scene.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0,0,main.viewWidth,main.viewHeight,0,0,scene.viewWidth,scene.viewHeight,
                    GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT,GL11.GL_NEAREST);
            main.bindWrite(false);
            program.setSampler("Scene",scene.getColorTextureId());
            program.setSampler("SceneDepth",scene.getDepthTextureId());
            program.setSampler("VoidWeave",mc.getTextureManager().getTexture(INTERIOR).getId());
            program.safeGetUniform("ViewProj").set(vp);
            program.safeGetUniform("InverseViewProj").set(new Matrix4f(vp).invert());
            program.safeGetUniform("Rift").set((float)origin.x,(float)origin.y,(float)origin.z);
            program.safeGetUniform("RiftAcross").set((float)right.x,0,(float)right.z);
            program.safeGetUniform("RiftNormal").set((float)normal.x,0,(float)normal.z);
            program.safeGetUniform("Viewport").set((float)main.viewWidth,(float)main.viewHeight);
            program.safeGetUniform("Ink").set(darkness);
            program.safeGetUniform("Pulse").set((float)((now/1_000_000_000.0)%120.0));
            program.safeGetUniform("Trace").set(beat.trace());
            program.safeGetUniform("Aperture").set(beat.aperture());
            program.safeGetUniform("Impact").set(beat.impulse());
            program.safeGetUniform("Spill").set(beat.spill());
            program.safeGetUniform("Suction").set(beat.suction());
            float effects=mc.options.screenEffectScale().get().floatValue();
            program.safeGetUniform("Shake").set(
                    BlackFoxRiftBeat.tremor(visualAge,beat.shake(),effects,false),
                    BlackFoxRiftBeat.tremor(visualAge,beat.shake(),effects,true));
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> program);
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            b.addVertex(-1,-1,0).setUv(0,0);
            b.addVertex(1,-1,0).setUv(1,0);
            b.addVertex(1,1,0).setUv(1,1);
            b.addVertex(-1,1,0).setUv(0,1);
            BufferUploader.drawWithShader(b.buildOrThrow());
            lastRender=now;
            rendered=true;
        } catch(RuntimeException problem) {
            failed=true;
            com.mojang.logging.LogUtils.getLogger().warn("Black Fox refraction switched to fallback",problem);
        } finally {
            main.bindWrite(false);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            if (old!=null) RenderSystem.setShader(() -> old);
        }
    }

    @SubscribeEvent public static void hideHand(RenderHandEvent event) {
        if (rendered && darkness>.83f) event.setCanceled(true);
    }
    static float amount() { return darkness; }
    static boolean applied() { return rendered; }

    @SubscribeEvent public static void clear(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level==null) { gate=null; darkness=0; last=0; resetBeat(); }
        if (scene!=null && (Minecraft.getInstance().level==null || System.nanoTime()-lastRender>5_000_000_000L)) {
            scene.destroyBuffers();scene=null;
        }
    }

    private static void resetBeat() {
        visualAge=-1; lastReportedAge=-1; gathering=false; traced=false; soundedBurst=0; stabilized=false; beat=BlackFoxRiftBeat.at(-1);
    }

    private static void cue(Minecraft mc,net.minecraft.sounds.SoundEvent sound,float pitch,float volume,String marker) {
        mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound,pitch,volume));
        if (marker!=null && Boolean.getBoolean("contractblade.voidRitualVerify"))
            com.mojang.logging.LogUtils.getLogger().info("NATIVE_BLACK_RIFT_BEAT {}",marker);
    }

    private BlackFoxRiftRefraction() {}
}
