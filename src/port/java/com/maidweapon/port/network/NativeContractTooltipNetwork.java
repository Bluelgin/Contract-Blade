package com.maidweapon.port.network;

import com.maidweapon.port.ContractBladeMod;
import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.mastery.NativeMasteryData;
import com.maidweapon.port.resonance.NativeResonanceService;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import io.netty.buffer.ByteBuf;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** On-demand owner-only presentation. The inventory and ledger, never the packet, supply the contract. */
public final class NativeContractTooltipNetwork {
    static final int NAME_LIMIT = 128;
    private static final long FRESH = 1_500_000_000L, EXPIRE = 3_000_000_000L;
    private static final Map<ServerPlayer,Long> LAST = new WeakHashMap<>();
    private static java.lang.ref.WeakReference<Player> clientPlayer = new java.lang.ref.WeakReference<>(null);
    private static long lastRequest;
    private static final Map<UUID,Cached> CACHE = new LinkedHashMap<>();
    private record Cached(View value,long received) {}

    public record Request(UUID ticket) implements CustomPacketPayload {
        public static final Type<Request> TYPE = typeOf("contract_tooltip_request");
        public static final StreamCodec<ByteBuf,Request> CODEC = StreamCodec.of(
            (b,v)->writeUuid(b,v.ticket), b->new Request(readUuid(b)));
        @Override public Type<Request> type(){return TYPE;}
    }

    /** level=0 means mastery is unavailable; max=0 means resonance is unavailable. */
    public record View(UUID ticket,String name,String model,boolean away,int favorability,int current,int max,
                       int level,int kills,int tier,int dragon,int wither,
                       NativeMasteryGoal goal,ContractTooltipSnapshot fox) implements CustomPacketPayload {
        public static final Type<View> TYPE = typeOf("contract_tooltip_view");
        public View {
            if(ticket==null||goal==null||fox==null||name.length()>NAME_LIMIT||!safeModel(model).equals(model)||favorability< -1||favorability>384
                ||current<0||max<0||max>1_000_000||current>max||level<0||level>10||kills<0
                ||tier<0||tier>5||dragon<0||wither<0)
                throw new IllegalArgumentException("Invalid contract tooltip");
        }
        public static final StreamCodec<ByteBuf,View> CODEC=StreamCodec.of((b,v)->{
            writeUuid(b,v.ticket);
            new FriendlyByteBuf(b).writeUtf(v.name,NAME_LIMIT);
            new FriendlyByteBuf(b).writeUtf(v.model,NAME_LIMIT);
            b.writeBoolean(v.away);
            for(int n:new int[]{v.favorability,v.current,v.max,v.level,v.kills,v.tier,v.dragon,
                v.wither}) net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(b,n);
            NativeMasteryGoal.write(b,v.goal);
            ContractTooltipSnapshot.write(b,v.fox);
        }, b->new View(readUuid(b),new FriendlyByteBuf(b).readUtf(NAME_LIMIT),
            new FriendlyByteBuf(b).readUtf(NAME_LIMIT),b.readBoolean(),
            net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),
            net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),
            net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),
            NativeMasteryGoal.read(b),ContractTooltipSnapshot.read(b)));
        @Override public Type<View> type(){return TYPE;}
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String id){
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,id));
    }
    private static void writeUuid(ByteBuf b,UUID id){b.writeLong(id.getMostSignificantBits());b.writeLong(id.getLeastSignificantBits());}
    private static UUID readUuid(ByteBuf b){return new UUID(b.readLong(),b.readLong());}

    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("3");
        registrar.playToServer(Request.TYPE,Request.CODEC,NativeContractTooltipNetwork::request);
        registrar.playToClient(View.TYPE,View.CODEC,NativeContractTooltipNetwork::receive);
    }

    private static void request(Request request,IPayloadContext context){
        if(!(context.player() instanceof ServerPlayer p)||p.getServer()==null||!p.getServer().isSameThread())return;
        long now=p.getServer().overworld().getGameTime();
        var before=LAST.get(p);
        if(before!=null&&now>=before&&now-before<5)return;
        LAST.put(p,now);
        // Look at the server's actual open menu (chest/table/creative inventory) and player inventory.
        var carried=p.containerMenu.getCarried();
        if(tryReply(p,request.ticket,carried,context))return;
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(tryReply(p,request.ticket,inv.getItem(i),context))return;
        var slots=p.containerMenu.slots;
        for(int i=0;i<Math.min(slots.size(),512);i++){
            var slot=slots.get(i);
            if(slot.container!=inv&&tryReply(p,request.ticket,slot.getItem(),context))return;
        }
    }

    private static boolean tryReply(ServerPlayer p,UUID ticket,ItemStack stack,IPayloadContext context){
        var view=describe(p,stack,ticket);
        if(view==null)return false;
        context.reply(view);
        return true;
    }

    public static View describe(ServerPlayer p,ItemStack stack,UUID ticket){
        try{
            var server=p.getServer();
            var owner=p.getUUID();
            var ref=NativeChannelService.displayReference(stack);
            if(server==null||!server.isSameThread()||ref==null||!ref.owner().equals(owner)
                ||!ref.ticket().equals(ticket)||!NativeCarriers.formalWeapon(stack))return null;
            var store=NativeContractStore.get(server);
            boolean sealed=ref.equals(NativeChannelService.selected(server,owner,stack));
            // Tooltip never acknowledges/reconciles a live lease or changes a contract.
            boolean away=!sealed&&ref.equals(NativeChannelService.recall(server,owner,stack,ref.maid()));
            if(!sealed&&!away)return null;
            var live=away?NativeChannelService.findLive(server,owner,ref):null;
            String name=sealed?store.readStoredDisplayName(ref,server.registryAccess()):
                live!=null&&live.hasCustomName()?live.getName().getString():"";
            int favorability=sealed?store.readStoredFavorability(ref):
                live!=null?Math.clamp(live.getFavorability(),0,384):-1;
            int current=sealed?NativeResonanceService.currentStored(server,owner,stack):
                live!=null?NativeResonanceService.currentLive(server,owner,live):-1;
            int max=current<0?0:NativeRules.resonance().maximum();
            var mastery=readMastery(p);
            String model = name.isBlank() ? safeModel(sealed ? store.readStoredModelId(ref)
                    : live != null ? live.getModelId() : "") : "";
            return new View(ref.ticket(),plainName(name),model,away,favorability,Math.clamp(current,0,max),max,
                mastery==null?0:mastery.level(),mastery==null?0:mastery.totalKills(),mastery==null?0:mastery.unlockedTier(),
                mastery==null?0:mastery.dragonKills(),mastery==null?0:mastery.witherKills(),
                NativeMasteryGoal.forPlayer(mastery),
                ContractTooltipSnapshot.describe(p,stack,mastery==null?0:mastery.level(),sealed||live!=null));
        }catch(RuntimeException invalid){return null;}
    }

    private static com.maidweapon.port.domain.mastery.MasteryProgress readMastery(ServerPlayer p){
        try{return NativeMasteryData.get(p.getServer()).read(p.getUUID());}
        catch(IllegalStateException|IllegalArgumentException invalid){return null;}
    }

    static String safeModel(String id) {
        if (id == null || id.isBlank() || id.length() > NAME_LIMIT || id.indexOf(':') <= 0) return "";
        return ResourceLocation.tryParse(id) == null ? "" : id;
    }

    static String plainName(String name){
        var clean=new StringBuilder();
        name.codePoints().filter(cp->!Character.isISOControl(cp)&&cp!='§'&&
            Character.getType(cp)!=Character.FORMAT&&Character.getType(cp)!=Character.SURROGATE)
            .limit(NAME_LIMIT/2).forEach(clean::appendCodePoint);
        return clean.toString().strip();
    }

    private static synchronized void receive(View view,IPayloadContext context){
        var p=context.player();
        if(!p.level().isClientSide)return;
        reset(p);
        CACHE.remove(view.ticket);
        if(CACHE.size()>=48)CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(view.ticket,new Cached(view,System.nanoTime()));
    }

    private static void reset(Player p){
        if(clientPlayer.get()!=p){clientPlayer=new java.lang.ref.WeakReference<>(p);CACHE.clear();lastRequest=0;}
    }

    public static synchronized View hover(Player p,UUID ticket){
        reset(p);
        long now=System.nanoTime();
        var cached=CACHE.get(ticket);
        long age=cached==null?EXPIRE:now-cached.received;
        if(age>=FRESH&&(lastRequest==0||now-lastRequest>=300_000_000L)){
            lastRequest=now;
            PacketDistributor.sendToServer(new Request(ticket));
        }
        return age<EXPIRE?cached.value:null;
    }

    private NativeContractTooltipNetwork(){}
}
