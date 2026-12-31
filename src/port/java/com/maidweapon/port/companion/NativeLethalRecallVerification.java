package com.maidweapon.port.companion;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Disposable exact-carrier test. Fake owners are not listed in the dedicated server player list. */
public final class NativeLethalRecallVerification {
    public static void run(ServerPlayer owner, EntityMaid maid, ItemStack blade) {
        var server = owner.getServer();
        var level = owner.serverLevel();
        var pos = maid.position();
        var id = maid.getUUID();
        var liveReference = NativeChannelService.displayReference(blade);
        var source = maid.damageSources().magic();
        float health = maid.getHealth();
        var maxAbsorption = maid.getAttribute(Attributes.MAX_ABSORPTION);
        double absorptionLimit = maxAbsorption.getBaseValue();
        try {
            maid.setHealth(6);
            maxAbsorption.setBaseValue(12);
            maid.setAbsorptionAmount(6);
            var absorbed = new LivingDamageEvent.Pre(maid, new DamageContainer(source, 6));
            require(!NativeLethalRecall.rescue(absorbed, owner) && !maid.isRemoved()
                    && maid.getAbsorptionAmount() == 6, "absorbed damage did not recall");
            maid.setAbsorptionAmount(0);
            owner.getInventory().setItem(7, blade.copy());
            var ambiguous = new LivingDamageEvent.Pre(maid, new DamageContainer(source, 20));
            require(!NativeLethalRecall.rescue(ambiguous, owner) && maid.getHealth() == 6,
                    "duplicate physical ticket did not recall into either copy");
            owner.getInventory().setItem(7, ItemStack.EMPTY);
        } finally {
            maid.setAbsorptionAmount(0);
            maxAbsorption.setBaseValue(absorptionLimit);
        }
        var invoked = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.function.Consumer<LivingDamageEvent.Pre> fixtureOwner = event -> {
            if (event.getEntity() == maid) invoked.set(NativeLethalRecall.rescue(event, owner));
        };
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, fixtureOwner);
        try {
            maid.invulnerableTime = 0;
            maid.hurt(source, 100);
        } finally {
            bus.unregister(fixtureOwner);
        }
        var stored = NativeChannelService.selected(server, owner.getUUID(), blade);
        require(invoked.get() && stored != null && maid.isRemoved() && level.getEntity(id) == null
                && stored.maid().equals(id) && stored.binding().equals(liveReference.binding())
                && !stored.ticket().equals(liveReference.ticket()) && NativeLethalRecall.resting(server, id),
                "real lethal damage recalled exactly one original, rotating the ticket");
        require(PortContractLifecycleTrial.manifest(level, pos, owner.getUUID(), blade, candidate -> {}) == null,
                "re-deploy blocked during recovery window");
        var clock = (ServerLevelData)server.overworld().getLevelData();
        long now = clock.getGameTime();
        try {
            clock.setGameTime(now + NativeLethalRecall.REST_TICKS);
            var returned = PortContractLifecycleTrial.manifest(level, pos, owner.getUUID(), blade, candidate -> {});
            require(returned != null && returned.getUUID().equals(id) && returned.getHealth() == 1
                    && returned.getMaidInv().getStackInSlot(0).getCount() == 19, "rest preserved actual injury and inventory");
            returned.setHealth(health);
            require(NativeCompanionService.recallRequested(owner, blade, returned), "clean up the injured fixture");
        } finally {
            clock.setGameTime(now);
        }
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_LETHAL_RECALL_PASS: actual lethal damage, same identity and inventory, duplicate-ticket denial and 300 tick rest");
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException("Lethal recall fixture: " + reason);
    }

    private NativeLethalRecallVerification() {}
}
