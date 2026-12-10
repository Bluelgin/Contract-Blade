package com.maidweapon.port.network;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class PortStatusNetworkTest {
    @Test void boundedStatusRoundTrip(){
        var b=Unpooled.buffer();
        try{
            var s=new PortStatusNetwork.Status(true,true,850,1000,UUID.randomUUID());
            PortStatusNetwork.Status.CODEC.encode(b,s);
            assertEquals(26,b.readableBytes());
            assertEquals(s,PortStatusNetwork.Status.CODEC.decode(b));
            assertThrows(IllegalArgumentException.class,()->new PortStatusNetwork.Status(false,false,1,1000,null));
            assertThrows(IllegalArgumentException.class,()->new PortStatusNetwork.Status(true,false,1001,1000,UUID.randomUUID()));
            assertThrows(IllegalArgumentException.class,()->new PortStatusNetwork.Status(true,false,1,1000,null));
        }finally{b.release();}
    }
    @Test void oathVisualCarriesServerBalanceAndUsesOriginalThirtyTickAsh(){
        var b=Unpooled.buffer();
        try {
            var burning=new PortStatusNetwork.OathVisual(true,185,1000);
            var ended=new PortStatusNetwork.OathVisual(false,0,1000);
            for(var visual:java.util.List.of(burning,ended)){
                PortStatusNetwork.OathVisual.CODEC.encode(b,visual);
                assertEquals(9,b.readableBytes());
                assertEquals(visual,PortStatusNetwork.OathVisual.CODEC.decode(b));
            }
            assertEquals(0f,new PortStatusNetwork.OathView(burning,100).ash(100,0));
            var ash=new PortStatusNetwork.OathView(ended,100);
            assertEquals(1f,ash.ash(100,0));
            assertEquals(.5f,ash.ash(115,0));
            assertTrue(ash.ash(129,.5f)>0);
            assertEquals(0f,ash.ash(130,0));
            assertThrows(IllegalArgumentException.class,()->new PortStatusNetwork.OathVisual(true,0,1000));
            assertThrows(IllegalArgumentException.class,()->new PortStatusNetwork.OathVisual(false,1001,1000));
        } finally {b.release();}
    }
}
