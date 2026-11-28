package com.maidweapon.port.network;

import com.maidweapon.port.ContractBladeMod;
import com.maidweapon.port.companion.NativeCompanionService;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.HandlerThread;

/** Same intent-only call and pre-enqueue flood gate as the maintained Forge network. */
public final class NativeCompanionNetwork {
    public record Call() implements CustomPacketPayload {
        public static final Type<Call> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,"companion_call"));
        public static final StreamCodec<ByteBuf,Call> CODEC=StreamCodec.of((buffer,value)->{},buffer->new Call());
        @Override public Type<Call> type(){return TYPE;}
    }
    public record SelectChannel(java.util.UUID expected,java.util.UUID target) implements CustomPacketPayload {
        public static final Type<SelectChannel> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,"select_channel"));
        public static final StreamCodec<ByteBuf,SelectChannel> CODEC=StreamCodec.of((b,v)->{
            b.writeLong(v.expected.getMostSignificantBits());b.writeLong(v.expected.getLeastSignificantBits());
            b.writeLong(v.target.getMostSignificantBits());b.writeLong(v.target.getLeastSignificantBits());
        },b->new SelectChannel(new java.util.UUID(b.readLong(),b.readLong()),new java.util.UUID(b.readLong(),b.readLong())));
        @Override public Type<SelectChannel> type(){return TYPE;}
    }
    private static void select(ServerPlayer player,SelectChannel packet){
        var server=player.getServer();
        if(server==null||!server.isSameThread()||!player.isAlive()||player.isSpectator()
            ||player.containerMenu!=player.inventoryMenu)return;
        var carrier=player.getMainHandItem();
        if(!(carrier.getItem() instanceof com.maidweapon.port.item.NativeContractSwordItem))return;
        boolean success=!com.maidweapon.port.oath.NativeOathService.active(player)
            &&com.maidweapon.port.storage.NativeChannelService.selectByTicket(server,player.getUUID(),carrier,packet.expected(),packet.target());
        if(success)player.getInventory().setChanged();
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(success?
            "maid_weapon.native.channel.changed":"maid_weapon.native.channel.denied"),true);
    }
    private static final Map<ServerPlayer,Long> LAST_CALL=new WeakHashMap<>();
    private static synchronized boolean accept(ServerPlayer player){
        long now=System.nanoTime();Long previous=LAST_CALL.get(player);
        if(previous!=null&&now-previous<100_000_000L)return false;
        LAST_CALL.put(player,now);return true;
    }
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("3").executesOn(HandlerThread.NETWORK);
        registrar.playToServer(SelectChannel.TYPE,SelectChannel.CODEC,(packet,context)->{
            if(context.player() instanceof ServerPlayer player&&accept(player))context.enqueueWork(()->select(player,packet));
        });
        registrar.playToServer(Call.TYPE,Call.CODEC,(packet,context)->{
            if(context.player() instanceof ServerPlayer player&&accept(player))
                context.enqueueWork(()->NativeCompanionService.toggle(player));
        });
    }
    private NativeCompanionNetwork(){}
}
