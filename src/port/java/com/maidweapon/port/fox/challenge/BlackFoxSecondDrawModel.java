package com.maidweapon.port.fox.challenge;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.IGeoRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.raw.pojo.Converter;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.raw.tree.RawGeometryTree;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.GeoBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;

import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

/** Independent mantle and beast rigs. No global animation state, optional shaders or gameplay entities. */
final class BlackFoxSecondDrawModel {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("maid_weapon:textures/entity/second_draw_fox.png");
    private static final ResourceLocation MANTLE = ResourceLocation.parse("maid_weapon:geo/second_draw_mantle.geo.json");
    private static final ResourceLocation BEAST = ResourceLocation.parse("maid_weapon:geo/second_draw_void.geo.json");
    private static int generation = -1;
    private static AnimatedGeoModel mantle, beast;

    static AnimatedGeoModel bake(InputStream stream) throws IOException {
        return new AnimatedGeoModel(GeoBuilder.getGeoBuilder().constructGeoModel(
                RawGeometryTree.parseHierarchy(Converter.fromInputStream(stream))));
    }

    private static void ensureLoaded() {
        BlackFoxBossResources.ensureLoaded();
        if (generation == BlackFoxBossResources.generation()) return;
        var resources = Minecraft.getInstance().getResourceManager();
        try (var first = resources.open(MANTLE); var second = resources.open(BEAST)) {
            mantle = bake(first);
            beast = bake(second);
            generation = BlackFoxBossResources.generation();
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read the Second Draw fox rigs", failure);
        }
    }

    /** Entity-space entry, before TLM's humanoid scale, pose and facing. Local forward is +Z. */
    static void render(BlackFoxBossEntity fox, float partial, PoseStack stack, MultiBufferSource buffers,
                       int light, float opening) {
        if (!fox.shadowMode() || !fox.shadowUnbound()) return;
        var stage = fox.shadowPattern();
        float age = fox.shadowAge(partial);
        if (stage == RELEASE && (!fox.shadowVoid() || age >= BlackFoxVoidBeat.RESCUE + 2)) return;
        ensureLoaded();
        Vec3 feet = fox.getPosition(partial);
        float heading = stage == DEVOUR || stage == RELEASE || stage == BREACH ? fox.shadowYaw()
                : (float)Math.toRadians(fox.yBodyRot);
        float clock = fox.level().getGameTime() % 24000 + partial;
        var pass = new Pass(buffers);
        if (!fox.shadowVoid() || stage == DEVOUR && age < 22) {
            float amount = stage == DEVOUR ? 1 - smooth(1,22,age) : 1;
            pass.place(new Frame(stage, age, clock, false, 0, 0), mantle, stack, feet,
                    fox.shadowArenaCenter(), heading, light, amount);
        }
        if (!fox.shadowVoid()) return;
        var at = stage == BREACH || stage == RELEASE ? fox.shadowCenter() : feet;
        float amount = 1;
        if (stage == DEVOUR) {
            // During the bite the new head must reach the old +2.92 mark without changing its combat size.
            double run = BlackFoxVoidBeat.approach(age) + 1.17 * smooth(23,37,age) * (1-smooth(37,54,age));
            at = fox.shadowArenaCenter().add(-Math.sin(heading)*run, BlackFoxVoidBeat.rise(age), Math.cos(heading)*run);
            amount = smooth(0,12,age);
        } else if (stage == RELEASE) {
            amount = BlackFoxVoidBeat.release(age);
        }
        float stride = stage == HUNT && age >= stage.impact && age <= stage.impact+8 ? .78f :
                (float)Math.min(1, fox.getDeltaMovement().horizontalDistance() * 4);
        pass.place(new Frame(stage,age,clock,true,stride,opening), beast, stack, feet, at, heading, light, amount);
    }

    record Frame(BlackFoxShadowPattern stage, float age, float clock, boolean giant, float stride, float opening) {
        float exposed() {
            if (stage == BREACH) return Math.max(Math.clamp(opening,0,1),
                    smooth(0,MARK_START,age) * (1-smooth(MARK_END,stage.length,age)));
            return stage == RELEASE ? 1-smooth(2,12,age) : 0;
        }

        float growth(String name) {
            if (stage != UNBOUND || name.equals("root")) return 1;
            // The shoulders condense first; the mask arrives last. Never flash a complete skeleton.
            float start = switch (name) {
                case "fore_l", "fore_r" -> 41;
                case "paw_l", "paw_r" -> 53;
                case "withers" -> 48;
                case "ribs_l", "ribs_r" -> 58;
                case "ash_l", "ash_r" -> 51;
                case "skull" -> 66;
                case "diadem", "eyes" -> 81;
                default -> 72;
            };
            return smooth(start, start + 18, age);
        }

        private float impact(float lead, float after) {
            return smooth(stage.impact-lead,stage.impact,age) * (1-smooth(stage.impact,stage.impact+after,age));
        }

        void pose(String name, PoseStack stack) {
            float side = name.endsWith("_l") ? -1 : 1;
            float breath = (float)Math.sin(clock*.103);
            float cut = exposed();
            float stagger = stage == OPEN ? smooth(0,7,age)*(1-smooth(stage.length-14,stage.length,age)) : 0;
            float twist = stage == DIVERT ? smooth(DIVERT_TURN-5,DIVERT_TURN+1,age)*(1-smooth(26,48,age)) : 0;
            float attack = stage == MAW || stage == SWEEP ? impact(15,12) : 0;
            float leap = stage == DEVOUR ? 1-smooth(25,39,age) : stage == HUNT ? impact(18,11) : 0;
            switch (name) {
                case "root" -> {
                    if (stage == RELEASE) stack.translate(0,-.64*smooth(0,15,age),0);
                    else if (!giant && stage == DEVOUR) stack.translate(0,.5*smooth(2,22,age),-.7*smooth(2,22,age));
                }
                case "withers" -> {
                    stack.translate(0,(giant?.038:.072)*breath-.135*leap-.10*cut-.41*stagger,0);
                    if (stagger > 0) stack.mulPose(Axis.ZP.rotation(.19f*stagger));
                }
                case "skull" -> {
                    stack.translate(0,-.213*cut-.14*attack-.15*stagger,-.143*cut);
                    stack.mulPose(Axis.YP.rotation(.095f*cut+.15f*twist));
                    stack.mulPose(Axis.XP.rotation((giant ? .019f*breath+.058f*cut : .129f+.019f*breath)+.11f*stagger-.12f*attack));
                    stack.mulPose(Axis.ZP.rotation(-.07f*cut+.15f*twist));
                }
                case "jaw" -> {
                    float gape = stage == DEVOUR && giant ? BlackFoxVoidBeat.jaw(age) : attack;
                    stack.mulPose(Axis.XP.rotation(.024f+.012f*breath+.79f*gape+.25f*cut+.13f*stagger));
                }
                case "ear_l", "ear_r" -> {
                    float turn = (float)Math.sin(clock*.093+side*2);
                    stack.mulPose(Axis.ZP.rotation(side*(turn*.035f-.11f*leap-.10f*cut)));
                }
                case "eyes" -> stack.scale(1, 1-.76f*stagger, 1);
                case "ribs_l", "ribs_r" -> stack.mulPose(Axis.ZP.rotation(side*(.046f*breath+.18f*stagger)));
                case "ash_l", "ash_r" -> {
                    stack.mulPose(Axis.XP.rotation((float)Math.sin(clock*.109+side)*.113f));
                    stack.mulPose(Axis.YP.rotation((float)Math.cos(clock*.077+side)*.081f));
                }
                case "fore_l","fore_r","hind_l","hind_r" -> {
                    boolean front = name.startsWith("fore");
                    float step = (float)Math.sin(clock*.55)*side*(front?1:-1)*stride;
                    if (!giant) {
                        stack.mulPose(Axis.ZP.rotation(.052f*side));
                        stack.mulPose(Axis.XP.rotation(.024f*breath+.084f*twist*side-.067f*stagger));
                    } else {
                        stack.translate(0,Math.max(0,step)*.21+.12*leap,0);
                        stack.mulPose(Axis.XP.rotation(.17f*step+(front?-.24f:.20f)*leap));
                    }
                }
                case "breach" -> stack.scale(cut, .55f+.45f*cut, 1);
                default -> {
                    if (name.startsWith("tail_") && name.length() == 7) {
                        int link = name.charAt(6)-'0';
                        float branch = name.charAt(5)=='l' ? -1 : name.charAt(5)=='r' ? 1 : 0;
                        float wave = clock*.079f - link*.54f + branch*1.7f;
                        stack.mulPose(Axis.YP.rotation((float)Math.cos(wave)*.047f));
                        stack.mulPose(Axis.XP.rotation((float)Math.sin(wave)*.057f-.063f*leap));
                    }
                }
            }
        }
    }

    /** One material per rig. Only close parts fade and the world-space hit location never moves. */
    record Pass(MultiBufferSource buffers) implements IGeoRenderer<BlackFoxBossEntity> {
        @Override public ResourceLocation getTextureLocation(BlackFoxBossEntity entity) { return TEXTURE; }
        @Override public MultiBufferSource getCurrentRTB() { return buffers; }

        void place(Frame f, AnimatedGeoModel model, PoseStack stack, Vec3 feet, Vec3 at, float heading,
                   int light, float alpha) {
            if (alpha <= .002f) return;
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            boolean near = eye.distanceToSqr(at) < 36;
            boolean translucent = near || alpha < .999f || f.stage==UNBOUND;
            var type = translucent ? RenderType.entityTranslucentCull(TEXTURE) : RenderType.entityCutoutNoCull(TEXTURE);
            VertexConsumer out = buffers.getBuffer(type);
            int lit = LightTexture.pack(Math.max(LightTexture.block(light),13), Math.max(LightTexture.sky(light),9));
            stack.pushPose();
            try {
                stack.translate(at.x-feet.x,at.y-feet.y,at.z-feet.z);
                stack.mulPose(Axis.YP.rotation(-heading));
                for (var root : model.topLevelBones()) draw(root, f, stack, out, lit, alpha, near);
            } finally {
                stack.popPose();
            }
        }

        void draw(AnimatedGeoBone bone, Frame f, PoseStack stack, VertexConsumer out,
                  int light, float alpha, boolean near) {
            String name = bone.getName();
            float growth = f.growth(name);
            if (growth < .005f || name.equals("breach") && f.exposed() < .01f) return;
            var pivot = bone.geoBone().pivot();
            float x = pivot.x/16, y = pivot.y/16, z = pivot.z/16;
            stack.pushPose();
            try {
                stack.translate(x,y,z);
                f.pose(name,stack);
                if (growth < 1) stack.scale(growth,growth,growth);
                stack.translate(-x,-y,-z);
                boolean glow = name.equals("breach") || name.equals("eyes");
                float opacity = alpha * growth;
                if (near && !name.equals("root")) {
                    // The renderer matrix is camera-relative. Evaluate each part's own centre: crossing a
                    // long tail should not make the whole fox disappear. The cut is the last part to fade.
                    if (name.equals("skull") || name.equals("jaw")) z += .64f;
                    var m = stack.last().pose();
                    float a=m.m00()*x+m.m10()*y+m.m20()*z+m.m30();
                    float b=m.m01()*x+m.m11()*y+m.m21()*z+m.m31();
                    float c=m.m02()*x+m.m12()*y+m.m22()*z+m.m32();
                    float range = (float)Math.sqrt(a*a+b*b+c*c);
                    opacity *= name.equals("breach") ? smooth(.09f,.37f,range) : smooth(.65f,1.44f,range);
                }
                if (opacity > .02f && bone.geoBone().cubes().getCubeCount() > 0) {
                    renderCubesOfBone(bone,stack,out,glow ? LightTexture.FULL_BRIGHT : light,
                            OverlayTexture.NO_OVERLAY,1,1,1,opacity);
                }
                for (var child : bone.children()) draw(child,f,stack,out,light,alpha,near);
            } finally {
                stack.popPose();
            }
        }
    }
    private BlackFoxSecondDrawModel() {}
}
