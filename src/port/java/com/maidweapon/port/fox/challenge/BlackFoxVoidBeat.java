package com.maidweapon.port.fox.challenge;

import net.minecraft.world.phys.Vec3;
import static com.maidweapon.port.fox.challenge.BlackFoxDomainBeat.smooth;

/** One rooted silhouette. DEVOUR retains its wire id; only the already-present mantle becomes solid. */
final class BlackFoxVoidBeat {
    static final int ROOT=8, LOWER=22, SWALLOW=37, LAND=47, END=60, RESCUE=16;

    /** The floor is shared with the mantle rig. Only the captive's raised feet descend. */
    static Vec3 position(Vec3 floor,float t) {
        return floor.add(0,BlackFoxPossessionBeat.HOVER*(1-smooth(LOWER,LAND,t)),0);
    }
    // Compatibility for the previous renderer until its model overlay lands.
    static double approach(float t) { return 0; }
    static double rise(float t) { return 0; }
    static float jaw(float t) {
        return smooth(LOWER,SWALLOW-5,t)*(1-smooth(SWALLOW-2,SWALLOW+2,t));
    }
    static float host(float t) { return 1-smooth(SWALLOW-4,SWALLOW+2,t); }
    static float rescued(float t) { return smooth(RESCUE-5,RESCUE+6,t); }
    static float release(float t) { return 1-smooth(2,RESCUE+2,t); }
    static float health(float max) { return Math.max(1,max*.24f); }
    private BlackFoxVoidBeat() {}
}
