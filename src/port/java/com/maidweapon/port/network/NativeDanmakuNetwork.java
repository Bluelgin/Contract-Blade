package com.maidweapon.port.network;
import com.maidweapon.port.danmaku.*;
import com.maidweapon.port.api.danmaku.DanmakuVisualEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.HandlerThread;
/** One-byte action only; no client damage, target, cost, or entitlement. */
public final class NativeDanmakuNetwork {
    public record Intent(int action) implements CustomPacketPayload {
        public static final Type<Intent> TYPE=new Type<>(ResourceLocation.parse("maid_weapon:danmaku_intent"));
        public static final StreamCodec<ByteBuf,Intent> CODEC=StreamCodec.of((b,v)->b.writeByte(v.action),b->new Intent(b.readUnsignedByte()));
        public Type<Intent> type(){return TYPE;}
    }
    public record Status(UUID ticket,int mastery) implements CustomPacketPayload{
        public static final Type<Status> TYPE=new Type<>(ResourceLocation.parse("maid_weapon:danmaku_status"));
        public static final StreamCodec<ByteBuf,Status> CODEC=StreamCodec.of((b,v)->{
            b.writeBoolean(v.ticket!=null);if(v.ticket!=null){b.writeLong(v.ticket.getMostSignificantBits());b.writeLong(v.ticket.getLeastSignificantBits());}b.writeByte(v.mastery);
        },b->new Status(b.readBoolean()?new UUID(b.readLong(),b.readLong()):null,b.readUnsignedByte()));
        public Type<Status> type(){return TYPE;}
    }
    private record Cached(Status value,long nanos){}
    private static final Map<Player,Cached> CACHE=new WeakHashMap<>();
    private static final Map<ServerPlayer,Long> INPUT=new WeakHashMap<>();
    private static synchronized boolean accept(ServerPlayer p){
        long now=System.nanoTime();Long old=INPUT.get(p);
        if(old!=null&&now-old<50_000_000L)return false;INPUT.put(p,now);return true;
    }
    public static void world(net.minecraft.server.level.ServerLevel level, DanmakuVisualEvent event) {
        var at = event.position();
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 48, event);
    }
    public static void register(RegisterPayloadHandlersEvent e){
        var r=e.registrar("3");
        r.playToClient(DanmakuVisualEvent.TYPE, DanmakuVisualEvent.CODEC, (event, context) -> {
            if (context.player().level().isClientSide)
                com.maidweapon.port.client.DanmakuWorldVisuals.accept(event);
        });
        r.playToClient(Status.TYPE,Status.CODEC,(v,c)->{if(c.player().level().isClientSide)synchronized(CACHE){CACHE.put(c.player(),new Cached(v,System.nanoTime()));}});
        r.executesOn(HandlerThread.NETWORK).playToServer(Intent.TYPE,Intent.CODEC,(v,c)->{
            if(v.action<0||v.action>4||!(c.player() instanceof ServerPlayer p)||!accept(p))return;
            c.enqueueWork(()->{if(v.action==4)DanmakuCombatService.airSwing(p);else DanmakuCombatService.cast(p,DanmakuForm.safe(v.action));});
        });
    }
    public static Status status(ServerPlayer p){
        var ref=DanmakuEligibility.context(p);
        return new Status(ref==null?null:ref.ticket(),ref==null?0:com.maidweapon.port.mastery.NativeMasteryData.get(p.getServer()).read(p.getUUID()).level());
    }
    public static Status cached(Player p){
        synchronized(CACHE){var c=CACHE.get(p);return c==null||System.nanoTime()-c.nanos>3_000_000_000L?null:c.value;}
    }
    private NativeDanmakuNetwork(){}
}
