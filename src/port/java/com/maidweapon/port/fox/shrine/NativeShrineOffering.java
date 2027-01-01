package com.maidweapon.port.fox.shrine;

import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import com.maidweapon.port.tlm.NativeIntrinsicSpirits;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Native two-click offering. Server reserves one stand to one payer; actual claim creates one ledger grant. */
public final class NativeShrineOffering {
    public static final String STAND_TAG="maid_weapon_shrine_offering";
    private static final String PAYER="MaidWeaponShrineOfferingPlayer",TAKEN="MaidWeaponShrineOfferingTaken";
    public static final ResourceLocation WHITE_ID=ResourceLocation.parse("maid_weapon:fox_white");
    public static boolean isProtected(ItemFrame stand){
        return NativeSlashBladeSupport.isStand(stand)&&stand.getTags().contains(STAND_TAG)
            &&!stand.getPersistentData().getBoolean(TAKEN)&&!stand.getItem().isEmpty();
    }
    public static boolean isHomeCarrier(ItemStack stack){
        return stack!=null&&!stack.isEmpty()&&stack.has(PortDataTypes.WHITE_FOX_HOME.get())&&NativeSlashBladeSupport.isWhite(stack);
    }
    public static boolean originalHome(ServerPlayer player,ItemStack stack){
        if(!isHomeCarrier(stack))return false;
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        var ref=NativeChannelService.displayReference(stack);
        return channels!=null&&channels.selectedIntrinsic().filter(WHITE_ID::equals).isPresent()
            &&ref!=null&&ref.owner().equals(player.getUUID())
            &&ref.maid().equals(NativeContractStore.intrinsicMaid(stack.get(PortDataTypes.WHITE_FOX_HOME.get())));
    }
    public static long totalKills(ServerPlayer player){
        long count=0;
        for(int i=0;i<player.getInventory().getContainerSize();i++)
            count+=NativeSlashBladeSupport.kills(player.getInventory().getItem(i));
        return count;
    }
    private static int required(){return MaidWeaponConfig.SPEC.isLoaded()?MaidWeaponConfig.SHRINE_WHITE_FOX_KILLS.get():520;}
    private static boolean near(ServerPlayer p,ItemFrame stand){
        return p!=null&&p.getServer()!=null&&p.getServer().isSameThread()&&p.isAlive()&&!p.isSpectator()
            &&p.level()==stand.level()&&!stand.isRemoved()&&p.distanceToSqr(stand)<=64&&p.containerMenu==p.inventoryMenu;
    }
    public static boolean canClaim(ServerPlayer p,ItemFrame stand){
        if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()||!near(p,stand)||!isProtected(stand)||!NativeSlashBladeSupport.isWhite(stand.getItem())
            ||p.isShiftKeyDown()||!p.getMainHandItem().isEmpty())return false;
        var data=stand.getPersistentData();
        return data.hasUUID(PAYER)&&data.getUUID(PAYER).equals(p.getUUID())&&totalKills(p)>=required();
    }
    public static void interact(PlayerInteractEvent.EntityInteract event){
        if(!(event.getEntity() instanceof ServerPlayer p)||!(event.getTarget() instanceof ItemFrame stand)||!isProtected(stand))return;
        com.maidweapon.port.fox.challenge.NativeShrineRitualSites.observe(stand);
        // Own this interaction; ordinary blade stands remain entirely in SlashBlade.
        event.setCancellationResult(InteractionResult.SUCCESS);event.setCanceled(true);
        if(!near(p,stand)||event.getHand()!=InteractionHand.MAIN_HAND)return;
        if(!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()){hint(p,"unavailable");return;}
        if(!NativeSlashBladeSupport.isWhite(stand.getItem())){hint(p,"unavailable");return;}
        if(p.isShiftKeyDown()){hint(p,"stop_sneaking");return;}
        var data=stand.getPersistentData();
        if(data.hasUUID(PAYER)&&!data.getUUID(PAYER).equals(p.getUUID())){hint(p,"reserved");return;}
        var held=p.getMainHandItem();
        if(totalKills(p)<required()){
            p.displayClientMessage(Component.translatable("maid_weapon.fox.offering.progress",totalKills(p),required()),true);return;
        }
        if(!data.hasUUID(PAYER)){
            if(!held.is(Items.CAKE)){hint(p,"offer_cake");return;}
            data.putUUID(PAYER,p.getUUID());held.shrink(1);
            p.sendSystemMessage(Component.translatable("maid_weapon.fox.offering.accepted"));hint(p,"empty_hand");return;
        }
        if(!held.isEmpty()){hint(p,"empty_hand");return;}
        var claimed=NativeIntrinsicSpirits.claimShrineWhite(p,stand);
        if(claimed.isEmpty()){hint(p,"unavailable");return;}
        NativeSlashBladeSupport.ensurePurifyingEdge(claimed);
        stand.setItem(ItemStack.EMPTY);data.putBoolean(TAKEN,true);
        p.setItemInHand(InteractionHand.MAIN_HAND,claimed);p.getInventory().setChanged();
    }
    private static void hint(ServerPlayer player,String key){
        player.displayClientMessage(Component.translatable("maid_weapon.fox.offering."+key),true);
    }
    private NativeShrineOffering(){}
}
