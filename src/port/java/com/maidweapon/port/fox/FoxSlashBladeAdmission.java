package com.maidweapon.port.fox;

/**
 * NeoForge 1.21.1 launch scope: exclusive SlashBlade fox features are closed by default.
 * The server's developer opt-in is deliberately not a gameplay config or datapack flag.
 * Registration, identity checks, return, transfer and escrow recovery are not admission paths.
 */
public final class FoxSlashBladeAdmission {
    public static boolean enabled() {
        return permitted((com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.developmentFoxSlashBlade")),
                (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && com.maidweapon.port.NativeBuildProfile.flag("contractblade.shrineVerify")));
    }
    static boolean permitted(boolean developerOptIn, boolean isolatedShrineFixture) {
        return developerOptIn || isolatedShrineFixture;
    }
    private FoxSlashBladeAdmission() { }
}
