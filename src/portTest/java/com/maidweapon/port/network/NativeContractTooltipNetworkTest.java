package com.maidweapon.port.network;

import io.netty.buffer.Unpooled;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeContractTooltipNetworkTest {
    @Test void displayCodecCarriesCompactUnicodeAndRealProgress() {
        var buf=Unpooled.buffer();
        var value=new NativeContractTooltipNetwork.View(UUID.randomUUID(),"白狐✦","",false,170,319,1000,6,586,4,2,0,new NativeMasteryGoal(3,20,5,""),ContractTooltipSnapshot.NONE);
        try {
            NativeContractTooltipNetwork.View.CODEC.encode(buf,value);
            assertTrue(buf.readableBytes()<80);
            assertEquals(value,NativeContractTooltipNetwork.View.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {buf.release();}
    }

    @Test void stripsControlsAndBoundsUnicodeWithoutCuttingEmoji() {
        assertEquals("白Fox",NativeContractTooltipNetwork.plainName(" 白\n§Fox\u202e "));
        String emoji="🦊";
        assertEquals(emoji.repeat(64),NativeContractTooltipNetwork.plainName(emoji.repeat(150)));
    }

    @Test void defaultNameUsesOnlyBoundedModelIdentifiers() {
        assertEquals("touhou_little_maid:hakurei_reimu", NativeContractTooltipNetwork.safeModel("touhou_little_maid:hakurei_reimu"));
        assertEquals("", NativeContractTooltipNetwork.safeModel("foo:bad name"));
        assertEquals("", NativeContractTooltipNetwork.safeModel("foo:" + "x".repeat(128)));
        assertEquals("", NativeContractTooltipNetwork.safeModel("unqualified"));
    }

    @Test void invalidMasteryAndResonanceAreNotAccepted() {
        var ticket=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,()->new NativeContractTooltipNetwork.View(
            ticket,"白狐","",false,170,0,1000,12,0,0,0,0,NativeMasteryGoal.DEFAULT,ContractTooltipSnapshot.NONE));
        assertThrows(IllegalArgumentException.class,()->new NativeContractTooltipNetwork.View(
            ticket,"白狐","",true,-1,300,0,1,0,0,0,0,NativeMasteryGoal.DEFAULT,ContractTooltipSnapshot.NONE));
    }
}
