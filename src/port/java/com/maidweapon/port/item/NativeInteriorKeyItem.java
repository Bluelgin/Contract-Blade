package com.maidweapon.port.item;

import com.maidweapon.port.interior.NativeInteriorService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class NativeInteriorKeyItem extends Item{
    public NativeInteriorKeyItem(){super(new Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE));}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var key=player.getItemInHand(hand);
        if(level.isClientSide)return InteractionResultHolder.success(key);
        if(!(player instanceof ServerPlayer p))return InteractionResultHolder.pass(key);
        boolean result=NativeInteriorService.inside(p)?NativeInteriorService.exit(p):NativeInteriorService.enter(p,NativeInteriorService.otherHand(p,hand),null);
        return result?InteractionResultHolder.success(key):InteractionResultHolder.fail(key);
    }
    @Override public boolean isFoil(ItemStack stack){return true;}
}
