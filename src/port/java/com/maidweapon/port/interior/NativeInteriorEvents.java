package com.maidweapon.port.interior;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import com.mojang.brigadier.arguments.StringArgumentType;

public final class NativeInteriorEvents {
    public static void commands(RegisterCommandsEvent e){
        if(Boolean.getBoolean("contractblade.nativeGameplayVerify"))e.getDispatcher().register(Commands.literal("contractportverifyinteriordeath")
            .requires(source->source.hasPermission(4)).executes(ctx->NativeInteriorDeathVerification.run(ctx.getSource().getLevel())));
        var root=Commands.literal("contractinterior")
            .then(Commands.literal("choose").then(Commands.argument("theme",StringArgumentType.word())
                .suggests((ctx,b)->{for(var t:ContractInteriorTerrainTheme.values())b.suggest(t.id());return b.buildFuture();})
                .executes(ctx->{var p=ctx.getSource().getPlayerOrException();var theme=ContractInteriorTerrainTheme.byId(StringArgumentType.getString(ctx,"theme")).orElse(null);
                    return theme!=null&&NativeInteriorService.enter(p,NativeInteriorService.heldForSelection(p),theme)?1:0;})))
            .then(Commands.literal("recover").executes(ctx->NativeInteriorService.recover(ctx.getSource().getPlayerOrException(),null)?1:0)
                .then(Commands.argument("binding",UuidArgument.uuid())
                    .executes(ctx->NativeInteriorService.recover(ctx.getSource().getPlayerOrException(),UuidArgument.getUuid(ctx,"binding"))?1:0)))
            .then(Commands.literal("reclaim").then(Commands.argument("receipt",UuidArgument.uuid())
                .executes(ctx->NativeInteriorDeathRecovery.reclaim(ctx.getSource().getPlayerOrException(),UuidArgument.getUuid(ctx,"receipt"))?1:0)))
            .then(Commands.literal("exit").executes(ctx->NativeInteriorService.exit(ctx.getSource().getPlayerOrException())?1:0));
        com.maidweapon.port.interior.home.ContractHomeCommands.addTo(root);
        e.getDispatcher().register(root);

    }
    public static void tick(PlayerTickEvent.Post e){if(e.getEntity() instanceof ServerPlayer p)NativeInteriorService.tick(p);}
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p&&e.getFrom().equals(NativeInteriorService.DIMENSION))NativeInteriorService.leaveUnexpectedly(p);}
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)NativeInteriorService.logout(p);}
    public static void stop(ServerStoppingEvent e){for(var p:e.getServer().getPlayerList().getPlayers())NativeInteriorService.logout(p);}
    public static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p){NativeInteriorService.recoveryHint(p);NativeInteriorDeathRecovery.hint(p);}
    }
    public static void respawn(PlayerEvent.PlayerRespawnEvent e){
        if(!e.isEndConquered()&&e.getEntity() instanceof ServerPlayer p){NativeInteriorService.recoveryHint(p);NativeInteriorDeathRecovery.hint(p);}
    }
    public static void recoveryBlock(PlayerInteractEvent.RightClickBlock e){
        if(e.getEntity() instanceof ServerPlayer p&&NativeInteriorService.recovering(p))e.setCanceled(true);
    }
    public static void recoveryEntity(PlayerInteractEvent.EntityInteract e){
        if(e.getEntity() instanceof ServerPlayer p&&NativeInteriorService.recovering(p))e.setCanceled(true);
    }
    public static void recoveryEntitySpecific(PlayerInteractEvent.EntityInteractSpecific e){
        if(e.getEntity() instanceof ServerPlayer p&&NativeInteriorService.recovering(p))e.setCanceled(true);
    }
    public static void recoveryAttack(AttackEntityEvent e){
        if(e.getEntity() instanceof ServerPlayer p&&NativeInteriorService.recovering(p))e.setCanceled(true);
    }
    public static void spawn(PlayerSetSpawnEvent e){if(e.getSpawnLevel().equals(NativeInteriorService.DIMENSION))e.setCanceled(true);}
    public static void toss(ItemTossEvent e){
        if(e.getPlayer() instanceof ServerPlayer p&&NativeInteriorService.inside(p)&&NativeInteriorService.protectedCarrier(p,e.getEntity().getItem())){
            e.setCanceled(true);p.getInventory().placeItemBackInInventory(e.getEntity().getItem().copy());
        }
    }
    public static void place(BlockEvent.EntityPlaceEvent e){if(e.getEntity() instanceof ServerPlayer p&&NativeInteriorService.inside(p)&&!NativeInteriorService.mayBuild(p,e.getPos()))e.setCanceled(true);}
    public static void breakBlock(BlockEvent.BreakEvent e){if(e.getPlayer() instanceof ServerPlayer p&&NativeInteriorService.inside(p)&&!NativeInteriorService.mayBuild(p,e.getPos()))e.setCanceled(true);}
    private NativeInteriorEvents(){}
}
