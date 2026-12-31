package com.maidweapon.port.network;

import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sent only to viewers of the matching server boss event. */
public record BlackFoxFeedback(UUID bar, int marks, int style, int seals, int entity, int pulse)
        implements CustomPacketPayload {
    private static final Type<BlackFoxFeedback> TYPE = new Type<>(ResourceLocation.parse("maid_weapon:fox_feedback"));
    static final StreamCodec<ByteBuf,BlackFoxFeedback> CODEC = StreamCodec.of((b,v) -> {
        b.writeLong(v.bar.getMostSignificantBits()).writeLong(v.bar.getLeastSignificantBits());
        b.writeByte(v.marks).writeByte(v.style).writeByte(v.seals).writeInt(v.entity).writeByte(v.pulse);
    }, b -> new BlackFoxFeedback(new UUID(b.readLong(), b.readLong()), b.readUnsignedByte(),
            b.readByte(), b.readUnsignedByte(), b.readInt(), b.readByte()));

    public BlackFoxFeedback {
        if (bar==null || marks<0 || marks>5 || style< -1 || style>2 || seals<0 || seals>4
                || pulse< -1 || pulse>5) throw new IllegalArgumentException("Invalid boss presentation");
    }

    @Override public Type<BlackFoxFeedback> type() { return TYPE; }

    public void send(ServerPlayer viewer) {
        if (!(viewer instanceof net.neoforged.neoforge.common.util.FakePlayer) && viewer.connection!=null)
            PacketDistributor.sendToPlayer(viewer,this);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("6").playToClient(TYPE, CODEC, (packet,ctx) -> {
            if (!ctx.player().level().isClientSide) return;
            if (packet.pulse >= 0) {
                com.maidweapon.port.client.BlackFoxCameraShake.contact(packet.entity,packet.pulse);
            } else {
                com.maidweapon.port.client.BlackFoxBossBar.state(packet.bar,packet.marks,packet.style,
                        packet.style>=0,packet.seals);
            }
        });
    }
}
