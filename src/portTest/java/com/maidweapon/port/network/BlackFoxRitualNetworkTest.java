package com.maidweapon.port.network;

import static com.maidweapon.port.network.BlackFoxRitualNetwork.*;
import static org.junit.jupiter.api.Assertions.*;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

class BlackFoxRitualNetworkTest {
    @Test void boundedServerPresentationWithOptionalWorldAnchor() {
        var bytes=Unpooled.buffer();
        try {
            var gate=new com.maidweapon.port.fox.challenge.BlackFoxWorldRift(
                new net.minecraft.core.BlockPos(1,3,17),net.minecraft.core.Direction.WEST);
            for (var view : new View[]{new View(CLEAR,0,null,-1),new View(PREVIEW,13,gate,-1),new View(PREVIEW,100,gate,140),
                    new View(SWALLOW,0,null,-1),new View(ARRIVE,0,null,-1)}) {
                View.CODEC.encode(bytes,view);
                assertEquals(view.phase()==PREVIEW?12:2,bytes.readableBytes());
                assertEquals(view,View.CODEC.decode(bytes));
            }
            assertThrows(IllegalArgumentException.class,()->new View(4,0,null,-1));
            assertThrows(IllegalArgumentException.class,()->new View(SWALLOW,100,null,-1));
            assertThrows(IllegalArgumentException.class,()->new View(PREVIEW,101,gate,0));
            assertThrows(IllegalArgumentException.class,()->new View(PREVIEW,29,gate,141));
            assertThrows(IllegalArgumentException.class,()->new View(CLEAR,0,null,0));
        } finally { bytes.release(); }
    }
}
