package com.maidweapon.port.progression;

import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.mastery.NativeMasteryData;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** The old inventory NBT predicates cannot see 1.21 contracts held by the world ledger. */
@EventBusSubscriber(modid="maid_weapon")
public final class ContractMilestones {
    private ContractMilestones() {}

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || (player.tickCount + player.getId()) % 20 != 0) return;
        evaluate(player);
    }

    static void evaluate(ServerPlayer player) {
        var server = player.server;
        var owner = player.getUUID();
        var inventory = player.getInventory();
        boolean needFavor = pending(player, "max_favorability");
        boolean needLevel = pending(player, "level_5") || pending(player, "level_10");
        if (!needFavor && !needLevel && !pending(player, "capture_maid")) return;
        for (int i=0; i<inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            var ref = NativeChannelService.displayReference(stack);
            if (ref==null || !owner.equals(ref.owner()) || !NativeCarriers.formalWeapon(stack)) continue;
            boolean sealed = ref.equals(NativeChannelService.selected(server, owner, stack));
            var live = !sealed && ref.equals(NativeChannelService.recall(server,owner,stack,ref.maid()))
                    ? NativeChannelService.findLive(server,owner,ref) : null;
            if (!sealed && live==null) continue;
            award(player, "capture_maid");
            if (needLevel) {
                try {
                    int level = NativeMasteryData.get(server).read(owner).level();
                    if (level>=5) award(player, "level_5");
                    if (level>=10) award(player, "level_10");
                } catch (IllegalStateException invalid) {
                    // Unsupported progression data cannot authorize a milestone.
                }
                needLevel = false;
            }
            if (!needFavor) return;
            int favor = sealed ? NativeContractStore.get(server).readStoredFavorability(ref) : live.getFavorability();
            if (favor>=384) {
                award(player, "max_favorability");
                return;
            }
        }
    }

    private static boolean pending(ServerPlayer player, String key) {
        var advancement = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("maid_weapon",key));
        return advancement!=null && !player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static void award(ServerPlayer player, String key) {
        var advancement = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("maid_weapon",key));
        if (advancement!=null && !player.getAdvancements().getOrStartProgress(advancement).isDone())
            player.getAdvancements().award(advancement,key);
    }
}
