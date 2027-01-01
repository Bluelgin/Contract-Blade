package com.maidweapon.port.ability.progression;

import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.init.PortDataTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Original route definitions are available, but only server-registered acquisition
 * may grant a route. Shrine White Fox is the first production origin; red remains deferred.
 */
public final class NativeGrowthBootstrap {
    public static boolean selectedOrigin(ServerPlayer p,ItemStack stack,String id){
        var channels=stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        return channels!=null&&channels.selectedIntrinsic().filter(r->r.toString().equals(id)).isPresent();
    }
    public static void register(){
        // White Fox requires the server-owned original-home ledger. Black Fox requires a settled victory receipt; red remains denied.
        // Datapacks cannot turn growth definitions into authorization.
        ContractAbilityRegistry.register(WhiteFoxBlessingGrowth.ID,(p,s)->(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && selectedOrigin(p,s,"maid_weapon_port_probe:white_fox_test")
                || com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()
                && com.maidweapon.port.fox.shrine.NativeShrineOffering.originalHome(p,s)
                && com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow.get(p.getServer()).hasVictory(p.getUUID())),WhiteFoxBlessingGrowth.FEATURES,
            WhiteFoxBlessingGrowth.PARAMETERS,WhiteFoxBlessingGrowth.fallback());
        ContractAbilityRegistry.register(BlackFoxSwordCoreGrowth.ABILITY,(p,s)->com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded()&&com.maidweapon.port.fox.challenge.NativeBlackFoxSwordArt.entitled(p,s),BlackFoxSwordCoreGrowth.FEATURES,
            BlackFoxSwordCoreGrowth.PARAMETERS,BlackFoxSwordCoreGrowth.fallback());
        AkatsukiDomainGrowth.register((p,s)->false);
        var id=ResourceLocation.fromNamespaceAndPath("maid_weapon_port_probe","verification_growth");
        var feature=ResourceLocation.fromNamespaceAndPath("maid_weapon_port_probe","verification");
        if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) ContractAbilityRegistry.register(id,(p,s)->selectedOrigin(p,s,"maid_weapon_port_probe:spirit"),java.util.Set.of(feature),
            java.util.Map.of(),new ContractAbilityDefinition(id,java.util.List.of(
                new ContractAbilityMilestone(2,java.util.Set.of(feature),java.util.Map.of()))));
    }
    private NativeGrowthBootstrap(){}
}
