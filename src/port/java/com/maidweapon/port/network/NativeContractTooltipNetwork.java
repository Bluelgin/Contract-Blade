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
    private static final Map<ServerPlayer,MasteryUpdate> LAST_MASTERY = new WeakHashMap<>();
    private static final GrowthCache GROWTH = new GrowthCache();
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

    /** Forge-style owner progression is independent of a particular weapon's
     * authority, resonance or a creative-menu copy. Server-to-client only. */
    public record MasteryUpdate(UUID owner,int level,int kills,int tier,int dragon,int wither,
                                NativeMasteryGoal goal) implements CustomPacketPayload {
        public static final Type<MasteryUpdate> TYPE=typeOf("contract_mastery_update");
        public MasteryUpdate {
            if(owner==null||goal==null||level<0||level>10||kills<0||tier<0||tier>5||dragon<0||wither<0
                ||level==0&&(kills!=0||tier!=0||dragon!=0||wither!=0||!goal.equals(NativeMasteryGoal.DEFAULT)))
                throw new IllegalArgumentException("Invalid owner mastery update");
        }
        public static final StreamCodec<ByteBuf,MasteryUpdate> CODEC=StreamCodec.of((b,v)->{
            writeUuid(b,v.owner);
            for(int n:new int[]{v.level,v.kills,v.tier,v.dragon,v.wither})net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(b,n);
            NativeMasteryGoal.write(b,v.goal);
        },b->new MasteryUpdate(readUuid(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),
                net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),
                net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),net.minecraft.network.codec.ByteBufCodecs.VAR_INT.decode(b),
                NativeMasteryGoal.read(b)));
        @Override public Type<MasteryUpdate> type(){return TYPE;}
        static MasteryUpdate fromView(UUID owner,View v){
            return new MasteryUpdate(owner,v.level(),v.kills(),v.tier(),v.dragon(),v.wither(),v.goal());
        }
    }

    /** Receive only the local player's immutable server snapshot. A changed
     * global count never makes a stale ticket a valid contract. */
    static final class GrowthCache {
        private MasteryUpdate latest;
        boolean receive(UUID local,MasteryUpdate value){
            if(value==null||!value.owner().equals(local))return false;
            if(value.equals(latest))return false;
            latest=value;return true;
        }
        MasteryUpdate display(UUID local,View fallback){
            // An owner-only push is not a ticket authorization. An absent
            // server-approved detail view must remain unrenderable.
            if(fallback==null)return null;
            return latest!=null&&latest.owner().equals(local)?latest:MasteryUpdate.fromView(local,fallback);
        }
        boolean stale(UUID local,View cached){
            return latest!=null&&latest.owner().equals(local)&&!latest.equals(MasteryUpdate.fromView(local,cached));
        }
        void clear(){latest=null;}
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String id){
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID,id));
    }
    private static void writeUuid(ByteBuf b,UUID id){b.writeLong(id.getMostSignificantBits());b.writeLong(id.getLeastSignificantBits());}
    private static UUID readUuid(ByteBuf b){return new UUID(b.readLong(),b.readLong());}

    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("4");
        registrar.playToServer(Request.TYPE,Request.CODEC,NativeContractTooltipNetwork::request);
        registrar.playToClient(View.TYPE,View.CODEC,NativeContractTooltipNetwork::receive);
        registrar.playToClient(MasteryUpdate.TYPE,MasteryUpdate.CODEC,NativeContractTooltipNetwork::receiveMastery);
    }

    private static void request(Request request,IPayloadContext context){
        if(!(context.player() instanceof ServerPlayer p)||p.getServer()==null||!p.getServer().isSameThread())return;
        long now=p.getServer().overworld().getGameTime();
        var before=LAST.get(p);
        if(before!=null&&now>=before&&now-before<5)return;
        LAST.put(p,now);
        var view=findView(p,request.ticket);
        if(view!=null){
            // If server rules or an operator changed the shared snapshot since
            // the last push, send the new owner state before the detail reply.
            syncMastery(p);context.reply(view);
        }
    }

    /** All client hovers, including the creative inventory, resolve the opaque
     * ticket against actual server-observed slots, never a client item snapshot. */
    public static View findView(ServerPlayer p,UUID ticket){
        if(p.getServer()==null||!p.getServer().isSameThread()||ticket==null)return null;
        var view=describe(p,p.containerMenu.getCarried(),ticket);
        if(view!=null)return view;
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            view=describe(p,inv.getItem(i),ticket);if(view!=null)return view;
        }
        var slots=p.containerMenu.slots;
        for(int i=0;i<Math.min(slots.size(),512);i++){
            var slot=slots.get(i);
            if(slot.container==inv)continue;
            view=describe(p,slot.getItem(),ticket);if(view!=null)return view;
        }
        return null;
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
            if(!sealed&&!away){
                int shared=NativeChannelService.interiorDisplayState(server,owner,stack,ref);
                sealed=shared==1;away=shared==2;
                if(!sealed&&!away)return null;
            }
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

    public static MasteryUpdate mastery(ServerPlayer p){
        var value=readMastery(p);
        return value==null?new MasteryUpdate(p.getUUID(),0,0,0,0,0,NativeMasteryGoal.DEFAULT)
            :new MasteryUpdate(p.getUUID(),value.level(),value.totalKills(),value.unlockedTier(),
                value.dragonKills(),value.witherKills(),NativeMasteryGoal.forPlayer(value));
    }

    public static void syncMastery(ServerPlayer p){
        if(p.getServer()==null||!p.getServer().isSameThread()||p.connection==null
                ||p instanceof net.neoforged.neoforge.common.util.FakePlayer)return;
        try{
            var next=mastery(p);
            if(next.equals(LAST_MASTERY.get(p)))return;
            PacketDistributor.sendToPlayer(p,next);
            LAST_MASTERY.put(p,next);
        }catch(RuntimeException failed){
            // Rendering/network availability must never prevent a genuine kill reward.
            com.mojang.logging.LogUtils.getLogger().warn("Owner mastery update failed",failed);
        }
    }
    private static void forceMastery(ServerPlayer p){LAST_MASTERY.remove(p);syncMastery(p);}
    public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer p)forceMastery(p);
    }
    public static void respawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event){
        if(event.getEntity() instanceof ServerPlayer p)forceMastery(p);
    }
    public static void dimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event){
        if(event.getEntity() instanceof ServerPlayer p)forceMastery(p);
    }
    public static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event){
        if(event.getEntity() instanceof ServerPlayer p&&p.tickCount%40==0)syncMastery(p);
    }
    public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p){LAST.remove(p);LAST_MASTERY.remove(p);}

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
        // The ticket reply provides a fallback before the first owner push.
        // In-flight old ticket replies may not overwrite the newer owner cache.
    }

    private static synchronized void receiveMastery(MasteryUpdate update,IPayloadContext context){
        var player=context.player();
        if(!player.level().isClientSide||!player.getUUID().equals(update.owner()))return;
        reset(player);
        if(GROWTH.receive(player.getUUID(),update))lastRequest=0;
    }

    private static void reset(Player p){
        if(clientPlayer.get()!=p){clientPlayer=new java.lang.ref.WeakReference<>(p);CACHE.clear();GROWTH.clear();lastRequest=0;}
    }

    public static synchronized MasteryUpdate displayMastery(Player p,View view){
        reset(p);return GROWTH.display(p.getUUID(),view);
    }

    public static synchronized View hover(Player p,UUID ticket){
        reset(p);
        long now=System.nanoTime();
        var cached=CACHE.get(ticket);
        long age=cached==null?EXPIRE:now-cached.received;
        if((age>=FRESH||cached!=null&&GROWTH.stale(p.getUUID(),cached.value()))
                &&(lastRequest==0||now-lastRequest>=300_000_000L)){
            lastRequest=now;
            PacketDistributor.sendToServer(new Request(ticket));
        }
        return age<EXPIRE?cached.value:null;
    }

    private NativeContractTooltipNetwork(){}
}
