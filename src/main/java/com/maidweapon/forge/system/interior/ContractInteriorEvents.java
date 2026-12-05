package com.maidweapon.forge.system.interior;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import com.maidweapon.forge.compat.tlm.TlmHomeBehaviorController;
import com.maidweapon.forge.system.deployment.ContractTransferSafetyService;
import com.maidweapon.forge.system.interior.home.ContractHomeRuntime;
import com.maidweapon.forge.system.interior.home.ContractInteriorGuideService;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Safety hooks around the contract-interior lifecycle. */
@Mod.EventBusSubscriber
public final class ContractInteriorEvents {
    @SubscribeEvent
    public static void onSkyClock(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getTickCount() % 20 != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!ContractInteriorService.isInside(player)) continue;
            String binding = player.getPersistentData().getCompound("MaidWeaponInteriorReturn").getString("Binding");
            var plot = ContractInteriorSavedData.get(server).find(binding);
            long time = server.overworld().getDayTime();
            boolean daylight = server.overworld().getGameRules().getBoolean(
                    net.minecraft.world.level.GameRules.RULE_DAYLIGHT);
            if (plot != null) {
                var state = plot.home();
                time = com.maidweapon.forge.system.interior.home.ContractHomeClock.skyTime(
                        state.mode, state.zone, java.time.Instant.now(), time);
                daylight = state.mode == com.maidweapon.forge.system.interior.home.ContractHomeClock.Mode.MINECRAFT_TIME
                        && daylight;
            }
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(
                    player.level().getGameTime(), time, daylight));
        }
    }
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (ContractInteriorService.isInside(player)
                && !ContractInteriorService.isGallerySession(player)
                && !ContractInteriorService.isRecoveryVisit(player)) {
            // Keep the physical active contract out of maid/external containers even
            // while a menu remains open. CloseEvent remains a second atomic boundary.
            ContractTransferSafetyService.rescueSelfStoredContract(player);
            ContractInteriorService.rescueActiveContractFromContainer(player);
        }
        ContractInteriorService.recoverFromVoid(player);
        if (player.tickCount % 20 != 0) return;
        if (!ContractHomeRuntime.attached(player)) ContractInteriorService.resumeHome(player);
        if (player.tickCount % 600 == 0) {
            ContractInteriorService.resumeHome(player);
            String binding = ContractInteriorService.activeOwnedBinding(player);
            if (!binding.isEmpty()) {
                var saved = ContractInteriorSavedData.get(player.getServer());
                ContractInteriorGuideService.give(player, saved, saved.getOrCreate(binding));
            }
        }
        ContractHomeRuntime.tick(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ContractInteriorService.prepareForLogout(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            ContractInteriorService.prepareForDeath(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeathDrops(LivingDropsEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player)
            ContractInteriorDeathRecovery.observeDrops(player, event.getDrops());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player)
            ContractInteriorDeathRecovery.hint(player);
    }

    @SubscribeEvent public static void onRecoveryUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player))
            event.setCanceled(true);
    }
    @SubscribeEvent public static void onRecoveryUseItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player)
                && !(event.getItemStack().getItem() instanceof com.maidweapon.forge.item.ContractInteriorKeyItem))
            event.setCanceled(true);
    }
    @SubscribeEvent public static void onRecoveryUseEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player))
            event.setCanceled(true);
    }
    @SubscribeEvent public static void onRecoveryUseEntitySpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getEntity() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player))
            event.setCanceled(true);
    }
    @SubscribeEvent public static void onRecoveryAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (ContractInteriorService.isActiveContract(player, event.getEntity().getItem())) {
            net.minecraft.world.item.ItemStack protectedStack = event.getEntity().getItem().copy();
            event.setCanceled(true);
            player.getInventory().placeItemBackInInventory(protectedStack);
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            "maid_weapon.message.interior.contract_drop_blocked"),
                    true
            );
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) ContractInteriorService.resumeHome(player);
    }

    @SubscribeEvent
    public static void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom().equals(ContractInteriorService.INTERIOR_LEVEL)
                && event.getEntity() instanceof ServerPlayer player) ContractInteriorService.leaveUnexpectedly(player);
    }

    @SubscribeEvent
    public static void onStop(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers())
            ContractInteriorService.prepareForLogout(player);
        ContractHomeRuntime.clear();
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player))
            event.setCanceled(true);
        else invalidate(event);
    }
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && ContractInteriorService.isRecoveryVisit(player))
            event.setCanceled(true);
        else invalidate(event);
    }
    private static void invalidate(BlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && level.dimension().equals(ContractInteriorService.INTERIOR_LEVEL))
            ContractHomeRuntime.invalidate(level, event.getPos());
    }
    @SubscribeEvent
    public static void onMaidTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        if (!event.getEntity().level().isClientSide && event.getEntity().tickCount % 20 == 0
                && event.getEntity() instanceof net.minecraft.world.entity.Mob maid)
            ContractHomeRuntime.guardResident(maid);
    }
    @SubscribeEvent
    public static void onManagedSeatDismount(EntityMountEvent event) {
        if (!event.isDismounting()
                || !(event.getEntityMounting() instanceof net.minecraft.world.entity.Mob maid)) return;
        if (TlmHomeBehaviorController.shouldKeepManagedSeat(maid, event.getEntityBeingMounted())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && level.dimension().equals(ContractInteriorService.INTERIOR_LEVEL))
            ContractHomeRuntime.invalidate(level, event.getEntity().blockPosition());
    }
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && level.dimension().equals(ContractInteriorService.INTERIOR_LEVEL))
            ContractHomeRuntime.invalidate(level, event.getEntity().blockPosition());
    }

    private ContractInteriorEvents() {
    }
}
