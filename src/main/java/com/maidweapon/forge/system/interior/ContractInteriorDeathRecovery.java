package com.maidweapon.forge.system.interior;

import com.maidweapon.forge.api.ContractAuthorization;
import com.maidweapon.forge.item.MaidInfusion;
import com.maidweapon.forge.system.contract.ContractCarrierData;
import com.maidweapon.forge.system.deployment.ContractTransferSafetyService;
import com.maidweapon.forge.system.oath.OathService;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The drop remains where vanilla created it. A visit enables pickup, not a second storage path. */
public final class ContractInteriorDeathRecovery {
    private static final String KEY = "maid_weapon.message.interior.";
    private static final int TRACKING_GRACE = 100;
    private record Expected(String binding, String maid) {}
    private static final Map<ServerPlayer, Expected> DYING = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> UNSEEN_SINCE = new WeakHashMap<>();

    static void prepareDrops(ServerPlayer player, String binding, ItemStack carrier) {
        DYING.remove(player);
        if (binding.isEmpty() || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        String maid = ContractCarrierData.getBoundMaidUUID(carrier);
        if (maid == null || maid.isBlank() || !matches(player, carrier, binding, maid)) return;
        DYING.put(player, new Expected(binding, maid));
    }

    static void observeDrops(ServerPlayer player, Collection<ItemEntity> drops) {
        var expected = DYING.remove(player);
        if (expected == null || !ContractInteriorService.isInside(player)) return;
        var plot = ContractInteriorSavedData.get(player.getServer()).find(expected.binding());
        if (!validPlot(plot)) return;
        ItemEntity original = null;
        for (ItemEntity drop : drops) {
            if (drop.isRemoved() || drop.level() != player.level()
                    || !matches(player, drop.getItem(), expected.binding(), expected.maid())) continue;
            if (original != null) return;
            original = drop;
        }
        if (original == null || !ContractInteriorService.insidePlot(original.blockPosition(), plot)) return;
        InteriorDeathDropData.get(player.getServer()).put(new InteriorDeathDropData.Receipt(
                player.getUUID(), expected.binding(), expected.maid(), original.getUUID(), original.blockPosition()));
    }

    private static boolean matches(ServerPlayer player, ItemStack stack, String binding, String maid) {
        return stack.getCount() == 1 && MaidInfusion.isInfused(stack)
                && !ContractTransferSafetyService.isProjectionPhantom(stack)
                && binding.equals(ContractCarrierData.getBindingId(stack))
                && maid.equals(ContractCarrierData.getBoundMaidUUID(stack))
                && ContractCarrierData.hasMaidEntityData(stack)
                && player.getStringUUID().equals(ContractCarrierData.getOwnerUUID(stack))
                && !ContractCarrierData.isContractSuperseded(stack)
                && ContractAuthorization.allows(player, stack);
    }

    private static boolean pickedUp(ServerPlayer player, InteriorDeathDropData.Receipt r) {
        return matches(player, ContractInteriorCarrierLocator.findPlayerContractByBinding(player, r.binding()),
                r.binding(), r.maid());
    }

    static void hint(ServerPlayer player) {
        for (var r : InteriorDeathDropData.get(player.getServer()).all(player.getUUID())) {
            player.sendSystemMessage(Component.translatable(KEY + "recover_hint",
                    r.at().getX(), r.at().getY(), r.at().getZ()).withStyle(style -> style
                    .withColor(ChatFormatting.AQUA).withClickEvent(
                            new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/contractinterior recover " + r.drop()))));
        }
    }

    public static boolean enter(ServerPlayer player, java.util.UUID dropId) {
        var server = player.getServer();
        if (server == null || !server.isSameThread() || !player.isAlive() || player.isSpectator()
                || player.containerMenu != player.inventoryMenu || OathService.active(player)
                || !player.level().dimension().equals(Level.OVERWORLD)) return unavailable(player);
        var data = InteriorDeathDropData.get(server);
        var r = data.all(player.getUUID()).stream().filter(value -> dropId == null || dropId.equals(value.drop()))
                .filter(value -> !pickedUp(player, value)).findFirst().orElse(null);
        if (r == null) return unavailable(player);
        var plot = ContractInteriorSavedData.get(server).find(r.binding());
        ServerLevel level = server.getLevel(ContractInteriorService.INTERIOR_LEVEL);
        if (level == null || !validPlot(plot) || !ContractInteriorService.insidePlot(r.at(), plot))
            return unavailable(player);
        Vec3 landing = landing(player, level, plot, r.at());
        if (landing == null) landing = landing(player, level, plot, ContractInteriorService.origin(plot).above());
        if (landing == null || !ContractInteriorService.beginRecoveryVisit(player, level, r.binding(), landing))
            return unavailable(player);
        UNSEEN_SINCE.remove(player);
        player.sendSystemMessage(Component.translatable(KEY + "recover_entered",
                r.at().getX(), r.at().getY(), r.at().getZ()).withStyle(style -> style.withClickEvent(
                new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/contractinterior exit"))));
        return true;
    }

    private static Vec3 landing(ServerPlayer player, ServerLevel level,
                                ContractInteriorSavedData.Plot plot, BlockPos around) {
        if (around.getY() < 30 || level.isOutsideBuildHeight(around)) return null;
        level.getChunkAt(around);
        for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3})
            for (int dx : new int[]{0, 1, -1, 2, -2})
                for (int dz : new int[]{0, 1, -1, 2, -2}) {
                    BlockPos pos = around.offset(dx, dy, dz);
                    if (!ContractInteriorService.insidePlot(pos, plot) || !level.hasChunkAt(pos)
                            || !level.getWorldBorder().isWithinBounds(pos) || !level.getFluidState(pos).isEmpty()
                            || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
                    Vec3 dest = Vec3.atBottomCenterOf(pos);
                    if (level.noCollision(player, player.getBoundingBox().move(dest.subtract(player.position())))) return dest;
                }
        return null;
    }

    private static boolean validPlot(ContractInteriorSavedData.Plot plot) {
        return plot != null && plot.generatedStage() > 0 && plot.hasTerrainTheme();
    }

    static void tick(ServerPlayer player, String binding) {
        if (!player.isAlive()) return;
        var r = InteriorDeathDropData.get(player.getServer()).get(player.getUUID(), binding);
        var plot = ContractInteriorSavedData.get(player.getServer()).find(binding);
        if (r != null && (pickedUp(player, r)
                || (player.serverLevel().getEntity(r.drop()) instanceof ItemEntity drop && !drop.isRemoved()
                    && validPlot(plot) && ContractInteriorService.insidePlot(drop.blockPosition(), plot)
                    && matches(player, drop.getItem(), binding, r.maid())))) {
            UNSEEN_SINCE.remove(player);
            return;
        }
        long now = player.getServer().overworld().getGameTime();
        if (now - UNSEEN_SINCE.computeIfAbsent(player, key -> now) >= TRACKING_GRACE
                && ContractInteriorService.exit(player))
            player.displayClientMessage(Component.translatable(KEY + "recover_drop_unseen"), true);
    }

    static void finish(ServerPlayer player, String binding) {
        UNSEEN_SINCE.remove(player);
        var data = InteriorDeathDropData.get(player.getServer());
        var r = data.get(player.getUUID(), binding);
        if (r != null && pickedUp(player, r)) data.remove(player.getUUID(), binding);
    }

    private static boolean unavailable(ServerPlayer player) {
        player.displayClientMessage(Component.translatable(KEY + "recover_unavailable"), true);
        return false;
    }

    private ContractInteriorDeathRecovery() {}
}
