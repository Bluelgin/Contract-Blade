package com.maidweapon.port.client;

import com.maidweapon.port.ContractBladeMod;
import com.mojang.logging.LogUtils;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** One local positional cue at a time. Timing remains owned by the existing ritual, not the sound device. */
final class BlackFoxRiftAudio {
    private static final boolean VERIFY = (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.voidRitualVerify"));

    private BlackFoxRiftBeat.Cue observed;
    private SimpleSoundInstance playing;
    private boolean observedPlaying;

    void advance(SoundManager sound, Vec3 source, long age, boolean confirmedStable) {
        if (VERIFY && playing != null && !observedPlaying && sound.isActive(playing)) {
            observedPlaying = true;
            LogUtils.getLogger().info("NATIVE_BLACK_RIFT_AUDIO_ACTIVE {}", observed.name());
        }
        var next = BlackFoxRiftBeat.Cue.at(age, confirmedStable);
        if (next == null || next == observed) return;
        stop(sound);
        observed = next;
        if (VERIFY) LogUtils.getLogger().info("NATIVE_BLACK_RIFT_BEAT {}", next.name());
        if (!next.onTime(age)) return; // Never fill a frame/packet stall with old transient impacts.
        var id = ResourceLocation.fromNamespaceAndPath(ContractBladeMod.ID, "black_fox.ritual." + next.asset);
        playing = new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(id), SoundSource.BLOCKS,
                .76f, 1.0f, RandomSource.create(), source.x, source.y, source.z);
        sound.play(playing);
    }

    /** Called on retreat, missed receipts and level transfer; a new clock can then start cleanly. */
    void reset(SoundManager sound) {
        stop(sound);
        observed = null;
    }

    void stop(SoundManager sound) {
        if (playing != null) {
            sound.stop(playing);
            if (VERIFY) LogUtils.getLogger().info("NATIVE_BLACK_RIFT_AUDIO_STOP {}", observed.name());
            playing = null;
        }
        observedPlaying = false;
    }
}
