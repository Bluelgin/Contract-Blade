package com.maidweapon.port;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class NativeBuildProfileTest {
    @Test void fixtureFlagsCannotChangePlayerProfile() {
        String key="contractblade.developmentFoxSlashBlade",old=System.getProperty(key);
        try {
            System.setProperty(key,"true");
            assertEquals(NativeBuildProfile.DEVELOPMENT,NativeBuildProfile.flag(key));
            assertEquals(NativeBuildProfile.DEVELOPMENT?"true":null,NativeBuildProfile.property(key));
            assertEquals(NativeBuildProfile.DEVELOPMENT,com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled());
        } finally {
            if(old!=null)System.setProperty(key,old);else System.clearProperty(key);
        }
    }
}
