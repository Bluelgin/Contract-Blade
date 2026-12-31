package com.maidweapon.port.client;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static com.maidweapon.port.client.BlackFoxRiftBeat.*;
import static com.maidweapon.port.client.BlackFoxRiftBeat.Cue.TRACE;
import static com.maidweapon.port.client.BlackFoxRiftBeat.Cue.BURST_1;
import static com.maidweapon.port.client.BlackFoxRiftBeat.Cue.BURST_2;
import static com.maidweapon.port.client.BlackFoxRiftBeat.Cue.BURST_3;
import static org.junit.jupiter.api.Assertions.*;

class BlackFoxRiftAudioTest {
    @Test void soundCuesFollowTheExistingRitualClock() {
        assertNull(Cue.at(-1,false));
        assertEquals(Cue.GATHER,Cue.at(0,false));
        assertEquals(TRACE,Cue.at(BlackFoxRiftBeat.GATHER,false));
        assertEquals(BURST_1,Cue.at(SNAP_AT,false));
        assertEquals(BURST_2,Cue.at(SECOND,false));
        assertEquals(BURST_3,Cue.at(THIRD,false));
        assertEquals(BURST_3,Cue.at(BlackFoxRiftBeat.STABLE,false));
        assertEquals(Cue.STABLE,Cue.at(BlackFoxRiftBeat.STABLE,true));
    }

    @Test void staleTransientsAreNotReplayedAfterAFrameStall() {
        assertTrue(BURST_2.onTime(SECOND));
        assertFalse(BURST_2.onTime(SECOND-1));
        assertTrue(BURST_2.onTime(SECOND+180_000_000L));
        assertFalse(BURST_2.onTime(SECOND+180_000_001L));
        assertFalse(BURST_2.onTime(THIRD));
    }

    @Test void everyCueResolvesToPositionableMonoVorbisAndTwoSubtitleTranslations() throws Exception {
        var base="/assets/maid_weapon/";
        try (var sounds=getClass().getResourceAsStream(base+"sounds.json");
             var en=getClass().getResourceAsStream(base+"lang/en_us.json");
             var zh=getClass().getResourceAsStream(base+"lang/zh_cn.json")) {
            assertNotNull(sounds);
            assertNotNull(en);
            assertNotNull(zh);
            var registry=JsonParser.parseReader(new InputStreamReader(sounds,StandardCharsets.UTF_8)).getAsJsonObject();
            var enUs=JsonParser.parseReader(new InputStreamReader(en,StandardCharsets.UTF_8)).getAsJsonObject();
            var zhCn=JsonParser.parseReader(new InputStreamReader(zh,StandardCharsets.UTF_8)).getAsJsonObject();
            for (var cue:Cue.values()) {
                var event=registry.getAsJsonObject("black_fox.ritual."+cue.asset);
                assertNotNull(event,cue.asset);
                var subtitle=event.get("subtitle").getAsString();
                assertTrue(enUs.has(subtitle));
                assertTrue(zhCn.has(subtitle));
                var source=event.getAsJsonArray("sounds").get(0).getAsJsonObject();
                assertEquals(12,source.get("attenuation_distance").getAsInt());
                var asset=source.get("name").getAsString();
                assertEquals("maid_weapon:black_fox/ritual/"+cue.asset,asset);
                try (var ogg=getClass().getResourceAsStream(base+"sounds/"+asset.split(":")[1]+".ogg")) {
                    assertNotNull(ogg,asset);
                    byte[] id=ogg.readNBytes(40);
                    assertEquals("OggS",new String(id,0,4,StandardCharsets.US_ASCII));
                    assertEquals("vorbis",new String(id,29,6,StandardCharsets.US_ASCII));
                    assertEquals(1,id[39],"stereo sources cannot be positioned");
                }
            }
        }
    }
}
