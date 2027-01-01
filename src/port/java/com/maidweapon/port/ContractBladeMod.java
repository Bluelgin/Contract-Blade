package com.maidweapon.port;

import com.mojang.logging.LogUtils;
import com.maidweapon.port.init.ProbeItems;
import com.maidweapon.port.network.PortStatusNetwork;
import com.maidweapon.port.recovery.NativeRecoveryDiagnostics;
import com.maidweapon.port.resonance.NativeRecoveryTick;
import com.maidweapon.port.mastery.NativeCombatCredits;
import com.maidweapon.port.oath.NativeOathService;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.tlm.NativeTlmRoundTripCommand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/** Native platform entry point. Incomplete development build; legacy-world import is not enabled. */
@Mod(ContractBladeMod.ID)
public final class ContractBladeMod {
    public static final String ID = "maid_weapon";
    public static final String FIXTURE_ID = "maid_weapon_port_probe";
    private static final Logger LOG = LogUtils.getLogger();

    public ContractBladeMod(IEventBus bus, ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON,com.maidweapon.port.config.MaidWeaponConfig.SPEC,"maid_weapon-common.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,com.maidweapon.port.config.ContractRulesConfig.SPEC,"maid_weapon-server.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,com.maidweapon.port.config.OathConfig.SPEC,"maid_weapon-oath-server.toml");
        if(com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.loaded())
            container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,com.maidweapon.port.fox.challenge.BlackFoxServerConfig.SPEC,"maid_weapon-black-fox-server.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,
                com.maidweapon.port.config.BlackFoxClientConfig.SPEC,"maid_weapon-black-fox-client.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,
                com.maidweapon.port.config.ContractVoiceClientConfig.SPEC,"maid_weapon-voice-client.toml");
        bus.addListener(com.maidweapon.port.network.BlackFoxFeedback::register);
        PortDataTypes.COMPONENTS.register(bus);
        bus.addListener(com.maidweapon.port.projection.NativeProjection::setup);
        PortDataTypes.ATTACHMENTS.register(bus);
        if (NativeBuildProfile.DEVELOPMENT) ProbeItems.ITEMS.register(bus);
        com.maidweapon.port.content.NativeContent.register(bus);
        com.maidweapon.port.fox.FoxModelPackBootstrap.install();
        com.maidweapon.port.fox.shrine.NativeShrineWorldgen.register(bus);
        com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.registerOptional(bus);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.fox.shrine.NativeFoxMaterialProtection::anvil);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.fox.shrine.NativeFoxMaterialProtection::grindstone);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.fox.shrine.NativeShrineOffering::interact);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow::interact);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow::protectFromDamage);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow::recoverInterrupted);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow::retryOnLogin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.item.NativeCarrierInteractions::captureDedicated);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.tlm.NativeSoulSlabService::interact);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.tlm.NativeSoulSlabService::captureInteraction);
        if (NativeBuildProfile.DEVELOPMENT) com.maidweapon.port.tlm.NativeIntrinsicSpirits.registerProbe();
        com.maidweapon.port.ability.progression.NativeGrowthBootstrap.register();
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.ability.progression.ContractAbilityReloadListener::register);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.ability.progression.ContractAbilityReloadListener::stopped);
        bus.addListener(PortStatusNetwork::register);
        bus.addListener(com.maidweapon.port.network.NativeContractTooltipNetwork::register);
        bus.addListener(com.maidweapon.port.network.BlackFoxRitualNetwork::register);
        bus.addListener(com.maidweapon.port.network.NativeDanmakuNetwork::register);
        com.maidweapon.port.api.danmaku.DanmakuRuntimeApi.install(new com.maidweapon.port.danmaku.DanmakuRuntimeRules());
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::attack);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::damage);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::tick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.projectile.DanmakuShotQueue::playerTick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::logout);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::dimension);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::death);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.danmaku.DanmakuCombatService::stop);
        bus.addListener(com.maidweapon.port.network.NativeCompanionNetwork::register);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.companion.NativeGuardService::beforeDamage);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.companion.NativeGuardService::afterDamage);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.companion.NativeGuardService::stop);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.companion.NativeCompanionService::tick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.companion.NativeCompanionService::logout);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.companion.NativeCompanionService::dimension);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.companion.NativeCompanionService::death);
        NeoForge.EVENT_BUS.addListener(NativeRecoveryDiagnostics::register);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.recovery.NativeRecoveryPhoto::register);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.recovery.NativeRecoveryPhoto::login);
        NeoForge.EVENT_BUS.addListener(NativeRecoveryTick::post);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.projection.NativeProjectionService::tick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.projection.NativeProjectionService::join);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.projection.NativeProjectionService::beforeTick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.projection.NativeProjectionService::drops);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.projection.NativeProjectionService::maidDeath);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.projection.NativeProjectionService::death);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.projection.NativeProjectionService::logout);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.projection.NativeProjectionService::dimension);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.projection.NativeProjectionService::stop);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.NativeWhiteFoxService::tick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.fox.NativeWhiteFoxService::beforeDamage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.companion.NativeLethalRecall::beforeDamage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.fox.NativeWhiteFoxService::afterDamage);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.NativeWhiteFoxService::logout);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.NativeWhiteFoxService::death);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.NativeWhiteFoxService::dimension);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.NativeWhiteFoxService::stop);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,NativeOathService::tick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,NativeOathService::damage);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,NativeOathService::damaged);
        NeoForge.EVENT_BUS.addListener(NativeOathService::logout);
        NeoForge.EVENT_BUS.addListener(NativeOathService::dimension);
        NeoForge.EVENT_BUS.addListener(NativeOathService::death);
        NeoForge.EVENT_BUS.addListener(NativeOathService::stop);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.recovery.NativeCheckpointService::stop);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, com.maidweapon.port.mastery.NativeEmblemCombat::incoming);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.mastery.NativeEmblemCombat::stop);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, NativeCombatCredits::joined);
        NeoForge.EVENT_BUS.addListener(NativeCombatCredits::logout);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.network.NativeContractTooltipNetwork::login);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.network.NativeContractTooltipNetwork::respawn);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.network.NativeContractTooltipNetwork::dimension);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.network.NativeContractTooltipNetwork::tick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.network.NativeContractTooltipNetwork::logout);
        NeoForge.EVENT_BUS.addListener(NativeCombatCredits::stop);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, NativeCombatCredits::damaged);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, NativeCombatCredits::death);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::commands);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::tick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeSharedInterior::tickResident);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeSharedInterior::travel);
        if((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.nativeGameplayVerify")))NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeSharedInteriorVerification::tick);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::dimension);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.interior.NativeInteriorEvents::logout);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.interior.NativeInteriorEvents::stop);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::login);
        if((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.nativeGameplayVerify"))) {
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.interior.NativeInteriorDeathVerification::mutateLast);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.interior.NativeInteriorDeathVerification::observeExperience);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,com.maidweapon.port.interior.NativeInteriorDeathVerification::observeOrb);
        }
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::respawn);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::recoveryBlock);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::recoveryEntity);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::recoveryEntitySpecific);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::recoveryAttack);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::spawn);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::toss);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::place);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.interior.NativeInteriorEvents::breakBlock);
        NeoForge.EVENT_BUS.addListener(com.maidweapon.port.mastery.NativeMasteryCommands::register);
        if (NativeBuildProfile.DEVELOPMENT) NeoForge.EVENT_BUS.addListener(NativeTlmRoundTripCommand::register);
        LOG.warn(NativeBuildProfile.DEVELOPMENT ? "Contract Blade native development build loaded; gameplay migration is incomplete. Do not upgrade existing worlds." : "Contract Blade 1.21.1 beta loaded. New worlds only; do not upgrade existing Forge contract worlds.");
    }
}
