package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;

/** One vanilla triangle batch. No reliance on particle settings, a screen lens, or custom materials. */
final class BlackFoxSecondCutVisuals {
    private BlackFoxSecondCutVisuals() {}

    static void render(List<BlackFoxBossEntity> visible, float partial, Vec3 eye) {
        // AFTER_PARTICLES already has the view rotation. Subtract the eye in double precision exactly once.
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        BlackFoxSecondCutInk.Vertex vertices = (x, y, z, argb) -> buffer.addVertex(x, y, z).setColor(argb);
        for (var fox : visible) {
            var stage = fox.shadowPattern();
            float t = fox.shadowAge(partial);
            double clock = fox.level().getGameTime() % 2400 + partial;
            double facing = Math.toRadians(fox.yBodyRot);
            if (fox.shadowUnbound() && !fox.shadowVoid() && stage != RELEASE && stage != DEVOUR) {
                mesh(vertices, fox.shadowArenaCenter(), eye, facing).feed(stage, t, clock);
            }
            if (t >= stage.length) continue;
            switch (stage) {
                case DUET -> mesh(vertices, fox.shadowCenter(), eye, fox.shadowYaw()).duet(t);
                case DIVERT, OPEN -> mesh(vertices, fox.shadowCenter(), eye, fox.shadowYaw())
                        .divert(stage, t, fox.shadowKnot(), facing - fox.shadowYaw(), clock);
                case DEVOUR -> {
                    var arena = fox.shadowArena();
                    long seed = BlackFoxInkVariation.cast(BlackFoxInkVariation.cell(arena.getX(),arena.getZ()),
                            fox.shadowStartedAt());
                    new BlackFoxGrowthInk(mesh(vertices,fox.shadowArenaCenter(),eye,fox.shadowYaw()),seed)
                            .draw(t,clock);
                }
                case BREACH -> mesh(vertices, fox.shadowCenter(), eye, fox.shadowYaw()).breach(t);
                case RELEASE -> {
                    if (fox.shadowVoid()) mesh(vertices, fox.shadowCenter(), eye, fox.shadowYaw()).rescue(t);
                }
                default -> { }
            }
        }
        var batch = buffer.build();
        if (batch == null) return;
        var previous = RenderSystem.getShader();
        var color = RenderSystem.getShaderColor();
        float r = color[0], g = color[1], b = color[2], a = color[3];
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(batch);
        } finally {
            RenderSystem.setShaderColor(r, g, b, a);
            if (previous != null) RenderSystem.setShader(() -> previous);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static BlackFoxSecondCutInk mesh(BlackFoxSecondCutInk.Vertex vertices, Vec3 at, Vec3 eye, double yaw) {
        return new BlackFoxSecondCutInk(vertices, at.x - eye.x, at.y - eye.y, at.z - eye.z, yaw);
    }
}
