package com.maidweapon.port.network;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.ability.progression.ContractAbilityDefinition;
import com.maidweapon.port.ability.progression.ContractAbilityMilestone;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContractTooltipSnapshotTest {
    @Test void followsReloadedMilestonesNotBuiltInLevelOrder() {
        var guard = WhiteFoxBlessingGrowth.id("blessing_guard");
        var cleanse = WhiteFoxBlessingGrowth.id("blessing_cleanse");
        var heal = WhiteFoxBlessingGrowth.id("blessing_heal");
        var health = WhiteFoxBlessingGrowth.id("health_bonus");
        var custom = new ContractAbilityDefinition(WhiteFoxBlessingGrowth.ID, List.of(
                new ContractAbilityMilestone(1, Set.of(guard), Map.of(health,.12)),
                new ContractAbilityMilestone(2, Set.of(guard), Map.of(health,.16)),
                new ContractAbilityMilestone(6, Set.of(guard,heal,cleanse), Map.of(health,.3))));
        var preview = ContractTooltipSnapshot.project(custom,1);
        assertTrue(ContractTooltipSnapshot.unlocked(preview,"blessing_guard"));
        assertFalse(ContractTooltipSnapshot.unlocked(preview,"blessing_heal"));
        assertEquals(.12,ContractTooltipSnapshot.value(preview,"health_bonus"));
        assertEquals(6,preview.getInt("next_level")); // The level 2 numerical-only adjustment is not an unlock.
        var next = preview.getList("next_features",Tag.TAG_STRING);
        assertEquals(List.of("blessing_cleanse","blessing_heal"),next.stream().map(Tag::getAsString).toList());
        assertFalse(ContractTooltipSnapshot.project(custom,6).contains("next_level"));
        assertTrue(ContractTooltipSnapshot.project(custom,0).isEmpty()); // corrupt/unknown player record is not Lv1.
        assertTrue(ContractTooltipSnapshot.project(null,5).isEmpty());
    }

    @Test void bothRoutePayloadsFitReadBudgetAtEveryLevel() {
        for (int level = 1; level <= 10; level++) {
            for (var kind : List.of(ContractTooltipSnapshot.Kind.WHITE, ContractTooltipSnapshot.Kind.BLACK)) {
                var definition = kind == ContractTooltipSnapshot.Kind.WHITE ? WhiteFoxBlessingGrowth.fallback() : BlackFoxSwordCoreGrowth.fallback();
                var route = ContractTooltipSnapshot.project(definition,level);
                var snapshot = new ContractTooltipSnapshot(kind,true,route);
                var buf = Unpooled.buffer();
                try {
                    ContractTooltipSnapshot.write(buf,snapshot);
                    assertTrue(buf.readableBytes()<4096);
                    assertEquals(snapshot,ContractTooltipSnapshot.read(buf));
                    assertFalse(buf.isReadable());
                    assertEquals(level < 10,route.contains("next_level"));
                } finally {buf.release();}
            }
        }
    }

    @Test void aTransferredSpiritOrUnknownOriginCannotClaimActiveGrowth() {
        var route = ContractTooltipSnapshot.project(WhiteFoxBlessingGrowth.fallback(),5);
        assertThrows(IllegalArgumentException.class,()->new ContractTooltipSnapshot(ContractTooltipSnapshot.Kind.TRANSFERRED_WHITE,false,route));
        assertThrows(IllegalArgumentException.class,()->new ContractTooltipSnapshot(ContractTooltipSnapshot.Kind.WHITE,true,new CompoundTag()));
        var shown = new ContractTooltipSnapshot(ContractTooltipSnapshot.Kind.WHITE,false,route);
        shown.route().remove("known");
        route.remove("known");
        assertTrue(shown.route().getBoolean("known"));
        var invalid = Unpooled.buffer().writeByte(255);
        try {assertThrows(IllegalArgumentException.class,()->ContractTooltipSnapshot.read(invalid));}
        finally {invalid.release();}
    }
}
