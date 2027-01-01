package com.maidweapon.port.fox.challenge;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.Commands;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** A short real-client preview of the original OBJ renderers in a disposable integrated world. */
final class BlackFoxVisualVerification {
    static void register(RegisterCommandsEvent event) {
        if (!(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify"))
                || !(com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.hostClaimVerify"))) return;
        event.getDispatcher().register(Commands.literal("contractportshadowvisual")
                .requires(source -> source.hasPermission(2) && (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shadowVisualVerify")))
                .executes(context -> {
                    var host=context.getSource().getPlayerOrException();
                    if(!BlackFoxIntegratedClaimVerification.fixture(host)) return 0;
                    var server=host.getServer(); var arena=server.getLevel(BlackFoxReturnPoint.ARENA);
                    if(arena==null || BlackFoxEncounters.get(host)!=null) return 0;
                    var origin=FoxChallengeArena.origin(FoxChallengeSavedData.get(server).cell(host.getUUID()));
                    FoxChallengeArena.build(arena,origin);
                    host.teleportTo(arena,origin.getX()+.5,origin.getY()+1,origin.getZ()+3.5,0,0);
                    var boss=BlackFoxBossCompat.spawn(host,origin);
                    if(boss==null) return 0;
                    boss.enableShadow();
                    LogUtils.getLogger().info("NATIVE_BLACK_SHADOW_VISUAL_READY");
                    return 1;
                }));
        event.getDispatcher().register(Commands.literal("contractportverifycorevisual")
                .requires(source -> source.hasPermission(2)).executes(context -> {
                    var host = context.getSource().getPlayerOrException();
                    if (!BlackFoxIntegratedClaimVerification.fixture(host)) return 0;
                    var server = host.getServer();
                    var arena = server.getLevel(BlackFoxReturnPoint.ARENA);
                    if (arena == null || BlackFoxEncounters.get(host) != null) return 0;
                    var origin = FoxChallengeArena.origin(FoxChallengeSavedData.get(server).cell(host.getUUID()));
                    FoxChallengeArena.build(arena,origin);
                    var spawn = FoxChallengeArena.bossSpawn(origin);
                    host.teleportTo(arena,spawn.getX()+.5,spawn.getY(),spawn.getZ()-8,0,0);
                    var boss = BlackFoxBossCompat.spawn(host,origin);
                    if (boss == null) return 0;
                    boss.combat().fight().start(BlackFoxFight.Skill.STAGGER);
                    var line = Vec3.atBottomCenterOf(spawn).add(0,2,-3);
                    if (BlackFoxBossCompat.spawnSeal(boss,line.add(2,0,0),0) == null
                            || BlackFoxBossCompat.spawnCore(boss,line.add(-2,0,0)) == null) return 0;
                    BlackFoxBossCompat.spawnMinorCut(boss,line.add(0,0,1),new Vec3(.25,.04,0));
                    LogUtils.getLogger().info("NATIVE_BLACK_CORE_VISUAL_READY");
                    return 1;
                }));
    }

    private BlackFoxVisualVerification() { }
}
