package com.maidweapon.port.fox;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoxSlashBladeAdmissionTest {
    @Test void defaultLaunchScopeClosed() {
        assertFalse(FoxSlashBladeAdmission.permitted(false, false));
    }
    @Test void explicitDevelopmentAndFixtureOptInsRemainAvailable() {
        assertTrue(FoxSlashBladeAdmission.permitted(true, false));
        assertTrue(FoxSlashBladeAdmission.permitted(false, true));
        assertTrue(FoxSlashBladeAdmission.permitted(true, true));
    }
}
