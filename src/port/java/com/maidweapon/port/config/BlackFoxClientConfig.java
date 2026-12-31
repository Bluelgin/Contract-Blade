package com.maidweapon.port.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client comfort only; never changes combat timing or server rules. */
public final class BlackFoxClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue PARRY_SHAKE;
    public static final ModConfigSpec.BooleanValue BOSS_IMPACT_SHAKE;
    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("combatFeedback");
        PARRY_SHAKE = builder.comment("Parry camera shake strength. Set 0 to disable; does not change aiming or combat.")
                .defineInRange("parryShakeStrength", .65, 0, 1);
        BOSS_IMPACT_SHAKE = builder.comment("Also shake briefly for nearby heavy Boss cuts. Parry shake strength controls both.")
                .define("bossImpactShake", true);
        builder.pop();
        SPEC = builder.build();
    }
    private BlackFoxClientConfig() { }
}
