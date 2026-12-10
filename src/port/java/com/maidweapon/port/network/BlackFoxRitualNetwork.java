package com.maidweapon.port.network;

import io.netty.buffer.ByteBuf;
import com.maidweapon.port.fox.challenge.BlackFoxWorldRift;
import com.maidweapon.port.fox.challenge.BlackFoxRitualTiming;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
    public record View(int phase, int edge, BlackFoxWorldRift rift, int age) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(ResourceLocation.parse("maid_weapon:black_fox_ritual_pulse"));
        static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeByte(v.phase); b.writeByte(v.edge);
            if (v.rift!=null) {
                b.writeLong(v.rift.foot().asLong());
                b.writeByte(v.rift.front().get2DDataValue());
                b.writeByte(v.age+1);
            }
        }, b -> {
            int phase=b.readUnsignedByte(),edge=b.readUnsignedByte();
            if (phase!=PREVIEW) return new View(phase,edge,null,-1);
            BlockPos foot=BlockPos.of(b.readLong());
            int direction=b.readUnsignedByte();
            if (direction>3) throw new IllegalArgumentException("Invalid rift direction");
            return new View(phase,edge,new BlackFoxWorldRift(foot,Direction.from2DDataValue(direction)),b.readUnsignedByte()-1);
        });
        public View {
            if (phase < CLEAR || phase > ARRIVE || edge < 0 || edge > 100 || phase != PREVIEW && (edge != 0 || age != -1)
                    || (phase == PREVIEW) != (rift != null) || age < -1 || age > BlackFoxRitualTiming.STABLE_TICKS)
                throw new IllegalArgumentException("Invalid Black Fox view state");
        }
        @Override public Type<View> type() { return TYPE; }
    }

    public record Receipt(View view, long received, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {}
    private static final Map<Player, Receipt> CLIENT = new WeakHashMap<>();

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("6").playToClient(View.TYPE, View.CODEC, (view, context) -> {
            var player = context.player();
            if (player.level().isClientSide) synchronized (CLIENT) {
                CLIENT.put(player, new Receipt(view, System.nanoTime(),player.level().dimension()));
            }
        });
    }

    public static Receipt receipt(Player player) {
        synchronized (CLIENT) { return CLIENT.get(player); }
    }

    public static void send(ServerPlayer player, int phase, int edge) {
        PacketDistributor.sendToPlayer(player, new View(phase, edge, null, -1));
    }

    public static void preview(ServerPlayer player, int edge, BlackFoxWorldRift rift, int age) {
        PacketDistributor.sendToPlayer(player, new View(PREVIEW, edge, rift, age));
    }

    private BlackFoxRitualNetwork() {}
}
