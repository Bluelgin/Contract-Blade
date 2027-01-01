package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.NativeBlackEscrowVerification.require;

import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.init.PortDataTypes;
import com.mojang.logging.LogUtils;
import mods.flammpfeil.slashblade.entity.BladeStandEntity;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Disposable dedicated QA only; adds no player authority to the production flow. */
final class BlackFoxVoidVerification {
    private static final BlockPos ANCHOR = new BlockPos(16, 101, 16);
    private static final String NAME = "Void QA Original";

    static void register(RegisterCommandsEvent event) {
        if (!(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.voidRitualVerify"))) return;
        event.getDispatcher().register(Commands.literal("contractportverifyvoid")
            .requires(source -> source.hasPermission(4) && source.getServer().isDedicatedServer()
                    && "CBVoidFixture".equals(source.getServer().getWorldData().getLevelName()))
            .then(Commands.argument("host", EntityArgument.player())
                .then(Commands.argument("guest", EntityArgument.player())
                    .then(Commands.argument("outsider", EntityArgument.player())
                        .then(Commands.argument("step", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx -> {
                            var name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "step");
                            return run(EntityArgument.getPlayer(ctx,"host"), EntityArgument.getPlayer(ctx,"guest"),
                                    EntityArgument.getPlayer(ctx,"outsider"),name);
                        }))))));
    }

    static void recordCrossing(ServerPlayer player,int age,boolean accepted) {
        if (fixture(player)) LogUtils.getLogger().info("NATIVE_BLACK_RIFT_CROSS {} age={} accepted={}",player.getGameProfile().getName(),age,accepted);
    }

    static void recordParty(ServerPlayer host,int guests) {
        if (fixture(host)) LogUtils.getLogger().info("NATIVE_BLACK_RIFT_PARTY guests={}",guests);
    }

    private static boolean fixture(ServerPlayer player) {
        return (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.voidRitualVerify")) && player.getServer().isDedicatedServer()
                && "CBVoidFixture".equals(player.getServer().getWorldData().getLevelName());
    }

    private static void placeAt(ServerPlayer p, BlackFoxWorldRift rift, double side, double lane) {
        var at=rift.base().add(rift.normal().scale(side)).add(rift.across().scale(lane));
        float yaw = rift.front().getOpposite().toYRot();
        BlackFoxChallengeTravel.move(p,p.getServer().overworld(),at.x,at.y,at.z,yaw,0);
    }

    private static boolean rightClick(ServerPlayer p, BladeStandEntity stand) {
        return NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, stand)).isCanceled();
    }

    private static int run(ServerPlayer host, ServerPlayer guest, ServerPlayer outsider,String step) {
        try {
            var server = host.getServer(); var level=server.overworld();
            require(host!=guest && guest!=outsider && outsider!=host && !host.isCreative()
                    && !guest.isCreative() && !outsider.isCreative(),"three connected survival identities");
            var escrow = NativeBlackFoxEscrow.get(server);
            if (step.equals("setup")) {
                var white = ANCHOR.subtract(NativeShrineRitualSites.BLACK_STAND).offset(NativeShrineRitualSites.WHITE_STAND);
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("slashblade:bladestand_2"));
                var a=BladeStandEntity.createInstanceFromPos(level,ANCHOR,Direction.NORTH,item);
                var w=BladeStandEntity.createInstanceFromPos(level,white,Direction.NORTH,item);
                w.addTag(NativeShrineOffering.STAND_TAG);
                for(int dx=-12;dx<=12;dx++) for(int dz=-12;dz<=12;dz++)
                    level.setBlockAndUpdate(ANCHOR.offset(dx,-1,dz),Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                level.setBlockAndUpdate(white.below(),Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                require(level.addFreshEntity(w) && level.addFreshEntity(a),"two shrine anchors");
                NativeShrineRitualSites.observe(w);
                var rift=BlackFoxWorldRift.locate(host,a);
                require(rift!=null,"authored floor has an open gate plane");
                // High-contrast columns behind the rift make actual refraction distinguishable from a glow sprite.
                for (int dx:new int[]{-2,2}) for(int y=0;y<5;y++)
                    level.setBlockAndUpdate(ANCHOR.offset(dx,y,-1),
                            (y%2==0?Blocks.POLISHED_DEEPSLATE:Blocks.CHISELED_QUARTZ_BLOCK).defaultBlockState());
                placeAt(host,rift,1.75,0);
                placeAt(guest,rift,1.75,.48);
                placeAt(outsider,rift,1.1,-.4);
                var blade=NativeSlashBladeSupport.newBlack(host.registryAccess());
                blade.set(DataComponents.CUSTOM_NAME,Component.literal(NAME));
                host.setItemInHand(InteractionHand.MAIN_HAND,blade);
                host.setShiftKeyDown(true);
                require(rightClick(host,a),"normal offering event");
                host.setShiftKeyDown(false);
                require(host.getMainHandItem().isEmpty() && a.getItem().getCount()==1
                        && BlackFoxVoidRitual.offeredBy(a,host.getUUID()),"single original moved to the stand");
                host.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GHAST_TEAR,2));
                require(rightClick(host,a) && host.getMainHandItem().getCount()==2,"arm without consuming");
            } else {
                var stand=level.getEntitiesOfClass(BladeStandEntity.class,new AABB(ANCHOR).inflate(2),
                        frame->frame.getPos().equals(ANCHOR)).getFirst();
                var rift=BlackFoxWorldRift.locate(host,stand);
                require(rift!=null,"expected rift geometry");
                switch(step) {
                    case "join" -> {
                        require(rightClick(outsider,stand) && rightClick(guest,stand),"ordinary offered stand interaction");
                        require(!escrow.pending(host.getUUID()),"proximity cannot reserve a sword");
                        placeAt(host,rift,.42,-.38);
                        placeAt(guest,rift,.42,.38);
                    }
                    case "look" -> {
                        require(host.serverLevel()==level && guest.serverLevel()==level
                                && !escrow.pending(host.getUUID()) && !stand.getItem().isEmpty()
                                && host.getMainHandItem().getCount()==2,
                                "standing in the void never sends or charges the party");
                    }
                    case "back" -> placeAt(host,rift,7.8,0);
                    case "view" -> placeAt(host,rift,1.45,0);
                    case "front" -> placeAt(host,rift,.42,-.38);
                    case "cross_owner" -> placeAt(host,rift,-.42,-.38);
                    case "cross_guest" -> placeAt(guest,rift,-.42,.38);
                    case "waiting" -> require(host.serverLevel()==level && guest.serverLevel()==level
                            && !escrow.pending(host.getUUID()) && host.getMainHandItem().getCount()==2,
                            "first crossing waits for partner");
                    case "fight" -> {
                        var boss=BlackFoxEncounters.get(host);
                        require(boss instanceof BlackFoxBossEntity,"native Shadow boss");
                        var fox=(BlackFoxBossEntity)boss;
                        require(fox.tickCount > 0 && host.serverLevel().getEntity(fox.getUUID()) == fox
                                && BlackFoxEncounters.registered(fox),
                                "live arena actor after admission; ticks=" + fox.tickCount + ", removal=" + fox.getRemovalReason());
                        require(BlackFoxEncounters.member(fox,guest) && outsider.serverLevel()==level
                                && !BlackFoxEncounters.member(fox,outsider),"only the invited partner entered");
                        require(stand.getItem().isEmpty() && escrow.pending(host.getUUID()),"original in custody");
                        require(host.getMainHandItem().is(Items.GHAST_TEAR)
                                && host.getMainHandItem().getCount()==1,"exactly one tear consumed");
                        // The real entry is 31 blocks away, outside the dormant boss's engagement radius.
                        // Walk the fixture into range before fast-forwarding; never bypass the gameplay gate.
                        var approach=FoxChallengeArena.bossSpawn(fox.arenaOrigin()).offset(0,0,-8);
                        require(BlackFoxChallengeTravel.safe(guest, host.serverLevel(), approach.getX()+.5,
                                approach.getY(), approach.getZ()+.5),"safe partner approach");
                        BlackFoxChallengeTravel.move(guest, host.serverLevel(), approach.getX()+.5,
                                approach.getY(), approach.getZ()+.5,0,0);
                        LogUtils.getLogger().info("NATIVE_BLACK_VOID_ACTOR id={} ticks={}", fox.getUUID(), fox.tickCount);
                        NativeBlackVictoryVerification.advanceToVoid(fox,guest);
                        var arena=host.serverLevel();
                        BlackFoxChallengeTravel.move(outsider,arena,host.getX(),host.getY(),host.getZ(),0,0);
                        require(!fox.hurt(outsider.damageSources().playerAttack(outsider),2000),"same-cell outsider cannot damage the final form");
                        BlackFoxChallengeTravel.move(outsider,level,18.4,101,16.5,90,0);
                        fox.invulnerableTime=0;
                        require(fox.hurt(guest.damageSources().playerAttack(guest),2000)
                                && BlackFoxEncounters.defeated(fox) && fox.shadowPattern()==BlackFoxShadowPattern.RELEASE
                                && fox.isAlive(),"guest wins for the host's original and rescues the black fox");
                    }
                    case "claim" -> {
                        require(host.serverLevel()==level && guest.serverLevel()==level
                                && NativeBlackFoxEscrow.isHomeCarrier(stand.getItem()),"both returned, original is ready");
                        require(rightClick(guest,stand) && !escrow.playerClaimed(guest.getUUID())
                                && NativeBlackFoxEscrow.isHomeCarrier(stand.getItem()),"guest cannot take original");
                        require(rightClick(host,stand) && escrow.playerClaimed(host.getUUID())
                                && stand.getItem().isEmpty(),"host claims one blade");
                        long copies=java.util.stream.IntStream.range(0,host.getInventory().getContainerSize())
                            .mapToObj(host.getInventory()::getItem)
                            .filter(b->stand.getUUID().equals(b.get(PortDataTypes.BLACK_FOX_HOME.get()))
                                 && b.getHoverName().getString().equals(NAME)).count();
                        require(copies==1 && !escrow.pickup(host,stand,false,true),"exact original, no replay");
                        var badge=server.getAdvancements().get(ResourceLocation.parse("maid_weapon:black_fox_witness"));
                        require(badge!=null && guest.getAdvancements().getOrStartProgress(badge).isDone(),
                                "guest receives only the witness advancement");
                    }
                    default -> throw new IllegalArgumentException("unexpected verification step");
                }
            }
            LogUtils.getLogger().info("NATIVE_BLACK_VOID_PASS {}",step);
            return 1;
        } catch (Exception problem) {
            LogUtils.getLogger().error("NATIVE_BLACK_VOID_FAIL {}",step,problem);
            return 0;
        }
    }
    private BlackFoxVoidVerification() {}
}
