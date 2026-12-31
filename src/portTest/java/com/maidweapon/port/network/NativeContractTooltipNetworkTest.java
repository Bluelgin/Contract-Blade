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

    @Test void ownerPushImmediatelyUpdatesCachedGrowthAndRequestsFreshRoute() {
        var owner=UUID.randomUUID();
        var ticket=UUID.randomUUID();
        var old=new NativeContractTooltipNetwork.View(ticket,"白狐","",false,170,319,1000,1,0,0,0,0,
            NativeMasteryGoal.DEFAULT,ContractTooltipSnapshot.NONE);
        var fresh=new NativeContractTooltipNetwork.MasteryUpdate(owner,2,1,1,0,0,NativeMasteryGoal.DEFAULT);
        var buf=Unpooled.buffer();
        try{
            NativeContractTooltipNetwork.MasteryUpdate.CODEC.encode(buf,fresh);
            var received=NativeContractTooltipNetwork.MasteryUpdate.CODEC.decode(buf);
            assertEquals(fresh,received);assertFalse(buf.isReadable());
            var cache=new NativeContractTooltipNetwork.GrowthCache();
            assertEquals(0,cache.display(owner,old).kills());
            assertTrue(cache.receive(owner,received));
            assertEquals(2,cache.display(owner,old).level());
            assertEquals(1,cache.display(owner,old).kills());
            assertNull(cache.display(owner,null),"owner broadcast is not a forged ticket authorization");
            assertTrue(cache.stale(owner,old),"refresh old ticket-specific route without discarding authorized identity");
            assertFalse(cache.receive(owner,received),"unchanged push is not a second update");
            var other=UUID.randomUUID();
            assertFalse(cache.receive(owner,new NativeContractTooltipNetwork.MasteryUpdate(other,10,999,5,0,0,NativeMasteryGoal.DEFAULT)));
            assertEquals(1,cache.display(owner,old).kills());
            var newTicket=new NativeContractTooltipNetwork.View(UUID.randomUUID(),"同一玩家另一把武器","",true,170,300,1000,2,1,1,0,0,
                    NativeMasteryGoal.DEFAULT,ContractTooltipSnapshot.NONE);
            assertFalse(cache.stale(owner,newTicket));
            assertEquals(received,cache.display(owner,newTicket),"player growth is not per-weapon");
            assertTrue(cache.receive(owner,new NativeContractTooltipNetwork.MasteryUpdate(owner,1,1,1,0,0,NativeMasteryGoal.DEFAULT)));
            assertEquals(1,cache.display(owner,newTicket).level(),"legitimate operator downgrade is not rejected");
            cache.clear();assertEquals(2,cache.display(owner,newTicket).level(),"connection replacement drops stale push");
            assertThrows(IllegalArgumentException.class,()->new NativeContractTooltipNetwork.MasteryUpdate(owner,0,1,0,0,0,NativeMasteryGoal.DEFAULT));
        }finally{buf.release();}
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
