package com.maidweapon.port.network;

import com.maidweapon.port.ContractBladeMod;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.oath.NativeOathService;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.NativeChannelService;
import io.netty.buffer.ByteBuf;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Read-only server status, correlated by opaque selected ticket, never a client-supplied identity. */
public final class PortStatusNetwork {
    public record Request() implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,"status_request"));
        public static final StreamCodec<ByteBuf,Request> CODEC=StreamCodec.of((b,v)->{},b->new Request());
        @Override public Type<Request> type(){return TYPE;}
    }
    public record OathToggle() implements CustomPacketPayload {
        public static final Type<OathToggle> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,"oath_toggle"));
        public static final StreamCodec<ByteBuf,OathToggle> CODEC=StreamCodec.of((b,v)->{},b->new OathToggle());
        @Override public Type<OathToggle> type(){return TYPE;}
    }
    public record Status(boolean authorized,boolean manifested,int current,int maximum,UUID ticket) implements CustomPacketPayload {
        public static final Type<Status> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,"status"));
        public Status {
            if(maximum<1 || maximum>1_000_000 || current<0 || current>maximum
                || authorized!=(ticket!=null) || (!authorized&&(current!=0||manifested)))
                throw new IllegalArgumentException("Invalid status");
        }
        public static final StreamCodec<ByteBuf,Status> CODEC=StreamCodec.of((b,v)->{
            b.writeBoolean(v.authorized);b.writeBoolean(v.manifested);b.writeInt(v.current);b.writeInt(v.maximum);
            if(v.authorized){b.writeLong(v.ticket.getMostSignificantBits());b.writeLong(v.ticket.getLeastSignificantBits());}
        },b->{
            boolean ok=b.readBoolean(),live=b.readBoolean();int current=b.readInt(),max=b.readInt();
            return new Status(ok,live,current,max,ok?new UUID(b.readLong(),b.readLong()):null);
        });
        @Override public Type<Status> type(){return TYPE;}
    }
    /** Display only; the server still owns session transitions and resonance spending. */
    public record OathVisual(boolean burning, int current, int maximum) implements CustomPacketPayload {
        public static final Type<OathVisual> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,"oath_visual"));
        public static final StreamCodec<ByteBuf,OathVisual> CODEC = StreamCodec.of((b,v)->{
            b.writeBoolean(v.burning); b.writeInt(v.current); b.writeInt(v.maximum);
        },b->new OathVisual(b.readBoolean(),b.readInt(),b.readInt()));
        public OathVisual {
            if (maximum < 1 || maximum > 1_000_000 || current < 0 || current > maximum || (burning && current == 0))
                throw new IllegalArgumentException("Invalid oath display");
        }
        @Override public Type<OathVisual> type(){return TYPE;}
    }
    public record OathView(OathVisual visual, long receivedTick) {
        static final int ASH_TICKS = 30;
        public float ash(long now, float partial) {
            return visual.burning() ? 0 : Math.clamp(1 - (now - receivedTick + partial) / ASH_TICKS, 0f, 1f);
        }
    }
    private record Cached(Status status,long receivedNanos){}
    private static final Map<Player,OathView> OATH_CACHE = new WeakHashMap<>();
    private static final Map<ServerPlayer,Long> LAST_REQUEST=new WeakHashMap<>();
    private static final Map<Player,Cached> CLIENT_CACHE=new WeakHashMap<>();
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("4");
        registrar.playToServer(Request.TYPE,Request.CODEC,PortStatusNetwork::request);
        registrar.playToServer(OathToggle.TYPE,OathToggle.CODEC,PortStatusNetwork::oath);
        registrar.playToClient(Status.TYPE,Status.CODEC,PortStatusNetwork::receive);
        registrar.playToClient(OathVisual.TYPE,OathVisual.CODEC,(visual,context)->{
            var p=context.player();
            if(p.level().isClientSide) OATH_CACHE.put(p,new OathView(visual,p.level().getGameTime()));
        });
    }
    private static final Map<ServerPlayer,Long> LAST_OATH=new WeakHashMap<>();
    private static void oath(OathToggle ignored,IPayloadContext context){
        if(!(context.player() instanceof ServerPlayer p)||p.getServer()==null||!p.getServer().isSameThread())return;
        long now=p.getServer().overworld().getGameTime();Long old=LAST_OATH.get(p);
        if(old!=null&&now>=old&&now-old<10)return;LAST_OATH.put(p,now);
        com.maidweapon.port.oath.NativeOathService.toggle(p);
    }
    private static void request(Request ignored,IPayloadContext context) {
        if(!(context.player() instanceof ServerPlayer player)||player.getServer()==null||!player.getServer().isSameThread())return;
        var server=player.getServer();
        long now=server.overworld().getGameTime();
        Long last=LAST_REQUEST.get(player);
        if(last!=null&&now>=last&&now-last<10)return;
        LAST_REQUEST.put(player,now);
        var status=heldStatus(player,player.getMainHandItem());
        if(!status.authorized()) status=heldStatus(player,player.getOffhandItem());
        context.reply(NativeDanmakuNetwork.status(player));
        context.reply(status);
        int burning=NativeOathService.visualBalance(player);
        if(burning>0) context.reply(new OathVisual(true,burning,NativeRules.resonance().maximum()));
    }
    private static Status heldStatus(ServerPlayer player,net.minecraft.world.item.ItemStack stack) {
        var server=player.getServer();var owner=player.getUUID();
        var ref=NativeChannelService.displayReference(stack);
        int maximum=NativeRules.resonance().maximum();
        if(ref==null||!owner.equals(ref.owner())) return new Status(false,false,0,maximum,null);
        int current=NativeResonanceService.currentStored(server,owner,stack);
        var live=current<0?NativeChannelService.selectedLive(server,owner,stack):null;
        if(live!=null) current=NativeResonanceService.currentLive(server,owner,live);
        return current<0 ? new Status(false,false,0,maximum,null)
            : new Status(true,live!=null,current,maximum,ref.ticket());
    }
    public static void publishOath(ServerPlayer player,boolean burning,int current) {
        if(player.connection==null||player instanceof net.neoforged.neoforge.common.util.FakePlayer||current<0) return;
        int maximum=NativeRules.resonance().maximum();
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
            new OathVisual(burning,Math.min(current,maximum),maximum));
    }
    public static OathView oathView(Player player) {
        var view=OATH_CACHE.get(player);
        if(view==null) return null;
        long age=player.level().getGameTime()-view.receivedTick();
        return age>=0 && age<OathView.ASH_TICKS ? view : null;
    }
    private static void receive(Status status,IPayloadContext context) {
        Player player=context.player();
        if(player.level().isClientSide)synchronized(CLIENT_CACHE){CLIENT_CACHE.put(player,new Cached(status,System.nanoTime()));}
    }
    public static Status cached(Player player) {
        synchronized(CLIENT_CACHE){
            var c=CLIENT_CACHE.get(player);
            return c==null||System.nanoTime()-c.receivedNanos()>3_000_000_000L?null:c.status();
        }
    }
    private PortStatusNetwork(){}
}
