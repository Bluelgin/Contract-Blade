package com.maidweapon.port.fox.challenge;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class BlackFoxShadowSound {
    static final DeferredRegister<SoundEvent> EVENTS=DeferredRegister.create(Registries.SOUND_EVENT,"maid_weapon");
    static final java.util.function.Supplier<SoundEvent> CUE=sound("cue"), SNAP=sound("snap"), RELEASE=sound("seal"),
            WASH=sound("wash"), TAIL=sound("tail"), RUSH=sound("rush"), FOLD=sound("fold");
    private static java.util.function.Supplier<SoundEvent> sound(String key) {
        String id="black_fox.shadow."+key;
        return EVENTS.register(id,()->SoundEvent.createFixedRangeEvent(ResourceLocation.parse("maid_weapon:"+id),48f));
    }
    private BlackFoxShadowSound() { }
}
