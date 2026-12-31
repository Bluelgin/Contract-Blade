package com.maidweapon.port.tlm;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.compat.NativeTaczProjection;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.projection.NativeProjection;
import com.maidweapon.port.projection.NativeProjectionService;
import com.mojang.logging.LogUtils;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.item.ModernKineticGunScriptAPI;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Optional disposable runtime test using the real TaCZ pack and script/reload implementation. */
final class NativeTaczVerification {
    static ItemStack rifle() {
        return GunItemBuilder.create().setId(ResourceLocation.parse("tacz:ak47"))
                .setAmmoCount(7).setAmmoInBarrel(true).build();
    }

    static void run(ServerPlayer owner, EntityMaid maid, ItemStack source) {
        check(NativeTaczProjection.compatible() && NativeTaczProjection.supports(source), "audited TaCZ runtime");
        var gun = (AbstractGunItem) source.getItem();
        var ammoId = TimelessAPI.getCommonGunIndex(gun.getGunId(source)).orElseThrow().getGunData().getAmmoId();
        var oldWeapon = new ItemStack(Items.IRON_SWORD);
        maid.setItemSlot(EquipmentSlot.MAINHAND, oldWeapon);
        maid.getMaidBauble().setStackInSlot(0, NativeContent.TASSEL.get().getDefaultInstance());
        var originalTask = maid.getTask();
        var originalAmmo = owner.getInventory().getItem(1);
        try {
            owner.getInventory().setItem(1, AmmoItemBuilder.create().setId(ammoId).setCount(14).build());
            maid.getMaidInv().setStackInSlot(0, AmmoItemBuilder.create().setId(ammoId).setCount(3).build());
            check(NativeProjectionService.maintain(owner, maid, source), "formal gun projection");
            var copy = maid.getMainHandItem();
            check(copy != source && NativeProjection.isCopy(copy) && NativeTaczProjection.loaded(copy) == 0
                && gun.getCurrentAmmoCount(source) == 7 && gun.hasBulletInBarrel(source), "no original ammo copied");
            check(gun.canReload(maid, copy), "real TaCZ reload sees ammo");
            var script = new ModernKineticGunScriptAPI();
            script.setShooter(maid);
            script.setItemStack(copy);
            check(script.hasAmmoToConsume() && script.consumeAmmoFromPlayer(6) == 6, "native script ammo debit");
            check(owner.getInventory().getItem(1).getCount() == 8 && maid.getMaidInv().getStackInSlot(0).getCount() == 3,
                    "owner first, no debit from maid");
            script.putAmmoInMagazine(6);
            check(NativeProjectionService.maintain(owner, maid, source) && maid.getMainHandItem() == copy
                    && NativeTaczProjection.loaded(copy) == 6, "projection identity and load retained");
            check(script.reduceAmmoOnce() && NativeTaczProjection.loaded(copy) == 5, "native weapon script spent a round");
            var index = TimelessAPI.getCommonGunIndex(gun.getGunId(source)).orElseThrow();
            check(com.tacz.guns.util.GunAmmoUnloadHelper.unloadAmmo(maid, copy, gun, index, true, -1) == 0
                    && NativeTaczProjection.loaded(copy) == 5, "native unload cannot materialize phantom ammo");
            check(NativeProjectionService.clear(maid) && ItemStack.isSameItemSameComponents(maid.getMainHandItem(), oldWeapon)
                    && maid.getTask() == originalTask, "restored actual weapon without changing work");
            check(owner.getInventory().getItem(1).getCount() == 13 && NativeTaczProjection.loaded(copy) == 0
                    && gun.getCurrentAmmoCount(source) == 7 && gun.hasBulletInBarrel(source), "returned only paid unused rounds");
            check(NativeProjectionService.clear(maid) && owner.getInventory().getItem(1).getCount() == 13,
                    "no second refund");
            check(IGun.getIGunOrNull(copy) != null, "native projection is the actual gun type");
            check(script.consumeAmmoFromPlayer(1) == 0 && maid.getMaidInv().getStackInSlot(0).getCount() == 3,
                    "detached stale script cannot charge the maid's inventory");
            var sourceData = source.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            gun.setDummyAmmoAmount(source, 5);
            try {
                check(NativeProjectionService.maintain(owner, maid, source), "virtual reserve projection");
                var phantom = maid.getMainHandItem();
                script.setItemStack(phantom);
                check(gun.getDummyAmmoAmount(phantom) == 5 && script.consumeAmmoFromPlayer(4) == 4
                        && gun.getDummyAmmoAmount(source) == 1, "debited only the real virtual reserve");
                script.putAmmoInMagazine(4);
                check(script.reduceAmmoOnce() && NativeProjectionService.clear(maid)
                        && gun.getDummyAmmoAmount(source) == 4 && owner.getInventory().getItem(1).getCount() == 13,
                        "virtual refunds never produce physical rounds");
            } finally {
                if (sourceData == null) source.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                else source.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, sourceData);
            }
        } finally {
            owner.getInventory().setItem(1, originalAmmo);
        }
        LogUtils.getLogger().info("NATIVE_TACZ_AMMO_PASS: actual native reload and shot debit, owner first, original untouched, unused refund once");
    }
    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException("Native weapon verification: TaCZ " + detail);
    }
    private NativeTaczVerification() {}
}
