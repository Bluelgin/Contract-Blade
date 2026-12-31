package com.maidweapon.port.danmaku;
import com.maidweapon.port.storage.*;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.tlm.NativeBaubleCapabilities;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
/** Only the real main-hand, STORED ordinary maid with an equipped talisman. */
public final class DanmakuEligibility {
    public static ContractReference context(ServerPlayer owner){
        if(owner==null||owner.getServer()==null||!owner.getServer().isSameThread()||!owner.isAlive()||owner.isSpectator()
            ||com.maidweapon.port.oath.NativeOathService.active(owner))return null;
        var carrier=owner.getMainHandItem();
        if(!NativeCarriers.formalWeapon(carrier))return null;
        var channels=carrier.get(com.maidweapon.port.init.PortDataTypes.CONTRACT_CHANNELS.get());
        if(channels!=null&&channels.selectedIntrinsic().isPresent())return null;
        var ref=NativeChannelService.selected(owner.getServer(),owner.getUUID(),carrier);
        return ref!=null&&NativeContractStore.get(owner.getServer()).originMatches(ref.maid(),Optional.empty())
            &&NativeBaubleCapabilities.storedDanmaku(owner.getServer(),ref)?ref:null;
    }
    private DanmakuEligibility(){}
}
