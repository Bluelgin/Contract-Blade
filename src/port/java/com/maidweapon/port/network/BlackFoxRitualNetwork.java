package com.maidweapon.port.network;

import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server-to-client presentation only. No client packet may request an admission or claim. */
public final class BlackFoxRitualNetwork {
    public static final int CLEAR = 0, PREVIEW = 1, SWALLOW = 2, ARRIVE = 3;
    public record View(int phase, int edge) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(ResourceLocation.parse("maid_weapon:black_fox_void"));
        static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeByte(v.phase); b.writeByte(v.edge);
        }, b -> new View(b.readUnsignedByte(), b.readUnsignedByte()));
        public View {
            if (phase < CLEAR || phase > ARRIVE || edge < 0 || edge > 100 || phase != PREVIEW && edge != 0)
                throw new IllegalArgumentException("Invalid Black Fox view state");
        }
        @Override public Type<View> type() { return TYPE; }
    }

    public record Receipt(View view, long received) {}
    private static final Map<Player, Receipt> CLIENT = new WeakHashMap<>();

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToClient(View.TYPE, View.CODEC, (view, context) -> {
            var player = context.player();
            if (player.level().isClientSide) synchronized (CLIENT) {
                CLIENT.put(player, new Receipt(view, System.nanoTime()));
            }
        });
    }

    public static Receipt receipt(Player player) {
        synchronized (CLIENT) { return CLIENT.get(player); }
    }

    public static void send(ServerPlayer player, int phase, int edge) {
        PacketDistributor.sendToPlayer(player, new View(phase, edge));
    }

    private BlackFoxRitualNetwork() {}
}
