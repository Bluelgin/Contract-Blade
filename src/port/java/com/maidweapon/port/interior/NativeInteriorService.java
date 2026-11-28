package com.maidweapon.port.interior;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.mastery.NativeMasteryData;
import com.maidweapon.port.oath.NativeOathService;
import com.maidweapon.port.storage.*;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Native interior entry/exit. The plot owns only coordinates and the native lease owns the real maid.
 * No force-loaded offline residents or second snapshot. Failed recall retains the session and actual entity.
 */
public final class NativeInteriorService {
    public static final ResourceKey<Level> DIMENSION=ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("maid_weapon:contract_interior"));
    private static final Set<UUID> TRANSITION=new HashSet<>();
    public static boolean inside(ServerPlayer p){return p.level().dimension().equals(DIMENSION);}
    private static boolean legal(ServerPlayer p){return p.getServer()!=null&&p.getServer().isSameThread()&&p.isAlive()&&!p.isSpectator()&&!NativeOathService.active(p);}
    public static ItemStack otherHand(ServerPlayer p,InteractionHand keyHand){return keyHand==InteractionHand.MAIN_HAND?p.getOffhandItem():p.getMainHandItem();}
    public static ItemStack heldForSelection(ServerPlayer p){
        if(p.getMainHandItem().is(NativeContent.INTERIOR_KEY.get()))return p.getOffhandItem();
        if(p.getOffhandItem().is(NativeContent.INTERIOR_KEY.get()))return p.getMainHandItem();
        return ItemStack.EMPTY;
    }
    public static BlockPos origin(ContractInteriorSavedData.Plot plot){
        return new BlockPos(ContractInteriorSavedData.originX(plot),ContractInteriorTerrainBuilder.ORIGIN_Y,ContractInteriorSavedData.originZ(plot));
    }
    private static boolean nearPlot(BlockPos pos,ContractInteriorSavedData.Plot plot){
        var o=origin(plot);int radius=ContractInteriorTerrainBuilder.radiusForStage(plot.generatedStage())+3;
        return Math.abs((long)pos.getX()-o.getX())<=radius&&Math.abs((long)pos.getZ()-o.getZ())<=radius;
    }
    static ContractInteriorSavedData.Plot activePlot(ServerPlayer p){
        var saved=ContractInteriorSavedData.get(p.getServer());var session=saved.session(p.getUUID());
        return session==null?null:saved.find(session.getUUID("binding").toString());
    }
    public static boolean mayBuild(ServerPlayer p,BlockPos pos){
        var plot=activePlot(p);return plot!=null&&plot.owner().equals(p.getUUID())&&nearPlot(pos,plot);
    }
    private static boolean same(ContractReference ref,CompoundTag s){
        return ref!=null&&ref.binding().equals(s.getUUID("binding"))&&ref.maid().equals(s.getUUID("maid"));
    }
    private static ItemStack findCarrier(ServerPlayer p,CompoundTag session){
        ItemStack found=ItemStack.EMPTY;
        var server=p.getServer();var owner=p.getUUID();
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var stack=p.getInventory().getItem(i);var display=NativeChannelService.displayReference(stack);
            if(!NativeCarriers.formalWeapon(stack)||!same(display,session)||!display.owner().equals(owner))continue;
            if(NativeChannelService.selected(server,owner,stack)==null&&NativeChannelService.selectedLive(server,owner,stack)==null)continue;
            // A duplicate active ticket is ambiguous; do not decide which physical carrier to mutate.
            if(!found.isEmpty()&&found!=stack)return ItemStack.EMPTY;
            found=stack;
        }
        return found;
    }
    private static void prompt(ServerPlayer p){
        p.sendSystemMessage(Component.translatable("maid_weapon.message.interior.choose_theme_title").withStyle(ChatFormatting.LIGHT_PURPLE));
        p.sendSystemMessage(Component.translatable("maid_weapon.message.interior.choose_theme_hint"));
        for(var theme:ContractInteriorTerrainTheme.values())
            p.sendSystemMessage(Component.literal("[ ").append(theme.title()).append(" ]")
                .withStyle(s->s.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/contractinterior choose "+theme.id()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,theme.description()))).append(" ").append(theme.description()));
    }
    public static boolean enter(ServerPlayer p,ItemStack carrier,ContractInteriorTerrainTheme chosen){
        if(!legal(p)||inside(p)||p.containerMenu!=p.inventoryMenu||!NativeCarriers.formalWeapon(carrier)||carrier!=heldForSelection(p))return message(p,"need_contract");
        var server=p.getServer();var owner=p.getUUID();var level=server.getLevel(DIMENSION);
        if(level==null)return message(p,"unavailable");
        var ref=NativeChannelService.selected(server,owner,carrier);
        var live=ref==null?NativeChannelService.selectedLive(server,owner,carrier):null;
        if(ref==null&&live!=null&&live.level()==level)ref=NativeChannelService.displayReference(carrier);
        if(ref==null)return message(p,"recall_first");
        var saved=ContractInteriorSavedData.get(server);
        var previous=saved.session(owner);
        if(previous!=null&&!same(ref,previous))return message(p,"missing_contract");
        var plot=saved.allocate(ref.binding(),owner,ref.maid());
        if(plot==null)return message(p,"unavailable");
        if(!plot.hasTerrainTheme()){
            if(chosen==null){prompt(p);return true;}
            if(!saved.chooseTerrain(ref.binding().toString(),chosen.id()))return message(p,"unavailable");
        }
        var profile=ContractInteriorProfile.from(NativeMasteryData.get(server).read(owner).level(),0);
        var at=origin(plot);
        ContractInteriorTerrainBuilder.ensureGenerated(level,at,profile,saved,ref.binding().toString());
        level.getChunkAt(at);
        if(live!=null&&!nearPlot(live.blockPosition(),plot))return message(p,"recall_first");
        if(carrier.has(com.maidweapon.port.init.PortDataTypes.CONTRACT_REFERENCE.get())&&!NativeChannelService.convertExternal(server,owner,carrier))return message(p,"unavailable");
        var session=returnPoint(p,ref);saved.session(owner,session);
        // Flush plot/session before crossing dimensions; this is not an atomic player/entity save.
        server.overworld().getDataStorage().save();
        TRANSITION.add(owner);
        try{
            p.teleportTo(level,at.getX()+.5,at.getY()+1.1,at.getZ()+.5,p.getYRot(),p.getXRot());p.fallDistance=0;
            if(!inside(p)){saved.session(owner,previous);return message(p,"unavailable");}
            if(live==null){
                var destination=new Vec3(at.getX()+2.5,at.getY()+1,at.getZ()+.5);
                live=PortContractLifecycleTrial.manifest(level,destination,owner,carrier,m->{m.setHomeModeEnable(false);m.setOrderedToSit(true);ContractResidentPositionService.restore(m,plot);});
                if(live==null){restore(p,session);saved.session(owner,previous);return message(p,"maid_restore_failed");}
            }
            live.setHomeModeEnable(false);live.setOrderedToSit(true);
            NativeContractStore.get(server).resident(NativeChannelService.displayReference(carrier),true);
            live.getPersistentData().putUUID("MaidWeaponInteriorBinding",ref.binding());
            plot.home().maidId=live.getUUID().toString();
            saved.setDirty();p.getInventory().setChanged();
            return message(p,"entered",true);
        }finally{TRANSITION.remove(owner);}
    }
    private static CompoundTag returnPoint(ServerPlayer p,ContractReference ref){
        var s=new CompoundTag();s.putUUID("binding",ref.binding());s.putUUID("maid",ref.maid());
        s.putString("dimension",p.level().dimension().location().toString());
        s.putDouble("x",p.getX());s.putDouble("y",p.getY());s.putDouble("z",p.getZ());s.putFloat("yaw",p.getYRot());s.putFloat("pitch",p.getXRot());
        return s;
    }
    private static boolean recall(ServerPlayer p,CompoundTag session){
        var carrier=findCarrier(p,session);if(carrier.isEmpty())return false;
        var server=p.getServer();var owner=p.getUUID();
        var stored=NativeChannelService.selected(server,owner,carrier);
        if(same(stored,session))return true;
        var maid=NativeChannelService.selectedLive(server,owner,carrier);
        if(maid==null||!maid.level().dimension().equals(DIMENSION)||!maid.getUUID().equals(session.getUUID("maid")))return false;
        var plot=ContractInteriorSavedData.get(server).find(session.getUUID("binding").toString());
        if(plot==null||!nearPlot(maid.blockPosition(),plot))return false;
        ContractResidentPositionService.remember(maid);
        boolean wasSit=maid.isOrderedToSit(),wasHome=maid.isHomeModeEnable();
        maid.setHomeModeEnable(false);maid.setOrderedToSit(false);
        maid.getPersistentData().remove("MaidWeaponInteriorBinding");
        if(!PortContractLifecycleTrial.capture((ServerLevel)maid.level(),maid,owner,p.getScoreboardName(),carrier)){
            if(!maid.isRemoved()){maid.setOrderedToSit(wasSit);maid.setHomeModeEnable(wasHome);maid.getPersistentData().putUUID("MaidWeaponInteriorBinding",session.getUUID("binding"));}
            return false;
        }
        p.getInventory().setChanged();return true;
    }
    public static boolean exit(ServerPlayer p){
        if(!legal(p)||!inside(p))return false;
        var saved=ContractInteriorSavedData.get(p.getServer());var session=saved.session(p.getUUID());
        if(session==null){emergency(p);return true;}
        if(!recall(p,session))return message(p,"recall_failed");
        TRANSITION.add(p.getUUID());
        try{
            restore(p,session);
            if(inside(p))return false;
            saved.session(p.getUUID(),null);return message(p,"left",true);
        }finally{TRANSITION.remove(p.getUUID());}
    }
    private static void restore(ServerPlayer p,CompoundTag s){
        var id=ResourceLocation.tryParse(s.getString("dimension"));var level=id==null?null:p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,id));
        double x=s.getDouble("x"),y=s.getDouble("y"),z=s.getDouble("z");
        if(level==null||level.dimension().equals(DIMENSION)||!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)
            ||Math.abs(x)>29_999_000||Math.abs(z)>29_999_000||y<level.getMinBuildHeight()||y>=level.getMaxBuildHeight()+16){emergency(p);return;}
        var pos=BlockPos.containing(x,y,z);level.getChunkAt(pos);
        var bounds=p.getBoundingBox().move(x-p.getX(),y-p.getY(),z-p.getZ());
        if(!level.getWorldBorder().isWithinBounds(pos)||!level.noCollision(p,bounds)){emergency(p);return;}
        p.teleportTo(level,x,y,z,s.getFloat("yaw"),s.getFloat("pitch"));p.fallDistance=0;
    }
    private static void emergency(ServerPlayer p){
        var world=p.getServer().overworld();var spawn=world.getSharedSpawnPos();
        p.teleportTo(world,spawn.getX()+.5,spawn.getY()+1,spawn.getZ()+.5,0,0);p.fallDistance=0;
    }
    public static void tick(ServerPlayer p){
        if(!p.isAlive()||TRANSITION.contains(p.getUUID()))return;
        var saved=ContractInteriorSavedData.get(p.getServer());var session=saved.session(p.getUUID());
        if(!inside(p)){
            if(session!=null&&p.tickCount%40==0&&recall(p,session))saved.session(p.getUUID(),null);
            return;
        }
        var plot=session==null?null:saved.find(session.getUUID("binding").toString());
        if(plot==null){emergency(p);return;}
        if(!nearPlot(p.blockPosition(),plot)||p.getY()<20){
            var at=origin(plot);p.teleportTo(p.serverLevel(),at.getX()+.5,at.getY()+1.1,at.getZ()+.5,p.getYRot(),p.getXRot());p.fallDistance=0;
        }
    }
    public static void leaveUnexpectedly(ServerPlayer p){
        if(TRANSITION.contains(p.getUUID()))return;
        var saved=ContractInteriorSavedData.get(p.getServer());var session=saved.session(p.getUUID());
        if(session!=null&&recall(p,session))saved.session(p.getUUID(),null);
    }
    public static void logout(ServerPlayer p){if(inside(p))exit(p);}
    public static boolean protectedCarrier(ServerPlayer p,ItemStack stack){
        var session=ContractInteriorSavedData.get(p.getServer()).session(p.getUUID());
        var ref=NativeChannelService.displayReference(stack);
        return session!=null&&same(ref,session)&&ref.owner().equals(p.getUUID());
    }
    private static boolean message(ServerPlayer p,String suffix){return message(p,suffix,false);}
    private static boolean message(ServerPlayer p,String suffix,boolean result){p.displayClientMessage(Component.translatable("maid_weapon.message.interior."+suffix),true);return result;}
    private NativeInteriorService(){}
}
