package com.maidweapon.port.interior;

import static org.junit.jupiter.api.Assertions.*;

import com.maidweapon.port.storage.ContractReference;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class InteriorDeathRecoveryDataTest {
    private final UUID owner=UUID.randomUUID();
    private final ContractInteriorSavedData data=new ContractInteriorSavedData();

    private ContractInteriorSavedData.Recovery allocate(UUID who){
        var ref=new ContractReference(UUID.randomUUID(),who,UUID.randomUUID(),UUID.randomUUID());
        var plot=data.allocate(ref.binding(),who,ref.maid());
        assertTrue(data.chooseTerrain(ref.binding().toString(),ContractInteriorTerrainTheme.PLAINS_GARDEN.id()));
        data.markGenerated(ref.binding().toString(),1);
        return new ContractInteriorSavedData.Recovery(ref,UUID.randomUUID(),NativeInteriorService.origin(plot).above());
    }

    @Test void oldSchemaHasNoAuthorityWithoutAnObservedDrop(){
        var drop=allocate(owner);
        var legacy=data.save(new CompoundTag(),null);
        legacy.remove("recoveries");
        var restored=ContractInteriorSavedData.load(legacy,null);
        assertNotNull(restored.find(drop.ref().binding().toString()));
        assertTrue(restored.recoveries(owner).isEmpty());
    }

    @Test void multiplePlotReceiptsKeepOrderAndOwnerAndClearIndependently(){
        var first=allocate(owner);var second=allocate(owner);
        var otherOwner=UUID.randomUUID();var other=allocate(otherOwner);
        data.recovery(owner,first);data.recovery(owner,second);data.recovery(otherOwner,other);
        var restored=ContractInteriorSavedData.load(data.save(new CompoundTag(),null),null);
        assertEquals(List.of(second,first),restored.recoveries(owner));
        assertNull(restored.recovery(otherOwner,first.ref().binding()));
        assertEquals(List.of(other),restored.recoveries(otherOwner));
        restored.removeRecovery(owner,second.ref().binding());
        assertEquals(List.of(first),restored.recoveries(owner));
    }

    @Test void outOfPlotAndDuplicateEvidenceCannotGrantAVisit(){
        var drop=allocate(owner);
        assertThrows(IllegalArgumentException.class,()->data.recovery(UUID.randomUUID(),drop));
        assertThrows(IllegalArgumentException.class,()->data.recovery(owner,new ContractInteriorSavedData.Recovery(
            drop.ref(),drop.drop(),drop.at().offset(ContractInteriorSavedData.CELL_SPACING,0,0))));
        data.recovery(owner,drop);
        var raw=data.save(new CompoundTag(),null);
        var drops=raw.getList("recoveries",Tag.TAG_COMPOUND);
        drops.add(drops.getFirst().copy());
        var restored=ContractInteriorSavedData.load(raw,null);
        assertNull(restored.recovery(owner,drop.ref().binding()));
        assertNotNull(restored.find(drop.ref().binding().toString()));
    }
}
