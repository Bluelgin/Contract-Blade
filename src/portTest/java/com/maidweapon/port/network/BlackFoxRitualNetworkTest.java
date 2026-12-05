package com.maidweapon.port.network;

import static com.maidweapon.port.network.BlackFoxRitualNetwork.*;
import static org.junit.jupiter.api.Assertions.*;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

class BlackFoxRitualNetworkTest {
    @Test void onlyTwoBytesForServerPresentation() {
        var bytes=Unpooled.buffer();
        try {
            for (var view : new View[]{new View(CLEAR,0),new View(PREVIEW,13),new View(SWALLOW,0),new View(ARRIVE,0)}) {
                View.CODEC.encode(bytes,view);
                assertEquals(2,bytes.readableBytes());
                assertEquals(view,View.CODEC.decode(bytes));
            }
            assertThrows(IllegalArgumentException.class,()->new View(4,0));
            assertThrows(IllegalArgumentException.class,()->new View(SWALLOW,100));
            assertThrows(IllegalArgumentException.class,()->new View(PREVIEW,101));
        } finally { bytes.release(); }
    }
}
