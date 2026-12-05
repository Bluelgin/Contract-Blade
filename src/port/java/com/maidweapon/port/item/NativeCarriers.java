package com.maidweapon.port.item;
import net.minecraft.world.item.ItemStack;
/** Server-owned item types, never a client-controlled tag or component claiming authority. */
public final class NativeCarriers {
 public static boolean formalWeapon(ItemStack s){return s!=null&&!s.isEmpty()&&(s.getItem() instanceof NativeContractSwordItem||com.maidweapon.port.fox.shrine.NativeShrineOffering.isHomeCarrier(s)||com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow.isHomeCarrier(s));}
 public static boolean accepts(ItemStack s){return s!=null&&!s.isEmpty()&&s.getCount()==1&&!com.maidweapon.port.projection.NativeProjection.isCopy(s)&&(formalWeapon(s)||s.getItem() instanceof ProbeContractCarrierItem||s.has(com.maidweapon.port.init.PortDataTypes.CONTRACT_REFERENCE.get())&&com.maidweapon.port.tlm.NativeSoulSlabService.filled(s));}
 private NativeCarriers(){}
}
