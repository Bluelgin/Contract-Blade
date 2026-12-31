package com.maidweapon.port.network;

import com.maidweapon.port.api.danmaku.DanmakuVisualEvent;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DanmakuVisualEventTest {
    private final ResourceLocation world = ResourceLocation.parse("minecraft:overworld");

    private DanmakuVisualEvent event(DanmakuVisualEvent.Kind kind, int form, int phase, Vec3 position) {
        return new DanmakuVisualEvent(kind, UUID.randomUUID(), UUID.randomUUID(), world, 100L,
                form, phase, 52, position, 45f);
    }

    @Test void preservesIdentityAndAtlasStageForEveryEffect() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var kind : DanmakuVisualEvent.Kind.values()) {
                var cue = event(kind, 3, 3, new Vec3(.25, 64, -.5));
                DanmakuVisualEvent.CODEC.encode(buf, cue);
                assertEquals(cue, DanmakuVisualEvent.CODEC.decode(buf));
                assertEquals(0, buf.readableBytes());
                assertTrue(cue.valid(world, 105));
            }
        } finally { buf.release(); }
    }

    @Test void rejectsWrongWorldStalePacketsAndBadGeometry() {
        var wave = DanmakuVisualEvent.Kind.WAVE;
        var cue = event(wave, 0, 0, Vec3.ZERO);
        assertFalse(cue.valid(ResourceLocation.parse("minecraft:the_nether"), 100));
        assertFalse(cue.valid(world, 106));
        assertFalse(cue.valid(world, 19));
        assertFalse(event(wave, -1, 0, Vec3.ZERO).valid(world, 100));
        assertFalse(event(wave, 0, 4, Vec3.ZERO).valid(world, 100));
        assertFalse(event(wave, 1, 1, new Vec3(Double.NaN, 0, 0)).valid(world, 100));
    }
}
