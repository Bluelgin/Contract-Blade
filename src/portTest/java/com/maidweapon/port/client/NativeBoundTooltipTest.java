package com.maidweapon.port.client;

import com.maidweapon.port.network.ContractTooltipSnapshot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeBoundTooltipTest {
    private static List<String> lines(ContractTooltipSnapshot snapshot) {
        var lines = new ArrayList<Component>();
        NativeBoundTooltip.appendFox(lines,snapshot);
        return lines.stream().map(line -> ((TranslatableContents)line.getContents()).getKey()).toList();
    }
    @Test void onsiteTooltipSeparatesPreviewFromActiveAndNeverDrawsUnownedRoute() {
        var data = new CompoundTag();
        data.putBoolean("known",true); data.putBoolean("blessing_guard",true);
        data.putInt("next_level",7);
        var next = new ListTag(); next.add(StringTag.valueOf("blessing_resonance")); data.put("next_features",next);
        var inactive = lines(new ContractTooltipSnapshot(ContractTooltipSnapshot.Kind.WHITE,false,data));
        assertTrue(inactive.contains("maid_weapon.tooltip.compact.white.guard"));
        assertFalse(inactive.contains("maid_weapon.tooltip.compact.white.oath"));
        assertTrue(inactive.contains("maid_weapon.tooltip.fox.next"));
        assertTrue(inactive.contains("maid_weapon.native.tip.contract.route_inactive"));
        assertFalse(inactive.contains("maid_weapon.tooltip.compact.equipped"));
        var active = lines(new ContractTooltipSnapshot(ContractTooltipSnapshot.Kind.WHITE,true,data));
        assertTrue(active.contains("maid_weapon.tooltip.compact.equipped"));
        assertEquals(List.of("maid_weapon.fox.tooltip.away"),lines(new ContractTooltipSnapshot(
                ContractTooltipSnapshot.Kind.TRANSFERRED_WHITE,false,new CompoundTag())));
        assertTrue(lines(new ContractTooltipSnapshot(ContractTooltipSnapshot.Kind.ORDINARY,false,new CompoundTag())).isEmpty());
    }
}
