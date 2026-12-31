package com.maidweapon.port.interior;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;

class SharedInteriorDataTest {
    @Test void legacyNamespacesRemainAndSharedIndexIsGloballyUnique(){
        var data=new ContractInteriorSavedData();var owner=UUID.randomUUID();var binding=UUID.randomUUID();var maid=UUID.randomUUID();
        var legacy=data.allocate(binding,owner,maid);
        assertTrue(data.chooseTerrain(binding.toString(),ContractInteriorTerrainTheme.PLAINS_GARDEN.id()));
        data.markGenerated(binding.toString(),2);
        var old=data.save(new CompoundTag(),null);old.putInt("schema",1);
        data=ContractInteriorSavedData.load(old,null);
        var shared=data.allocateShared(owner);
        assertNotEquals(legacy.index(),shared.index());
        assertEquals(shared.index(),data.allocateShared(owner).index());
        assertNotEquals(shared.index(),data.allocateShared(UUID.randomUUID()).index());
        assertTrue(data.chooseTerrain(ContractInteriorSavedData.sharedKey(owner),ContractInteriorTerrainTheme.HILL_GARDEN.id()));
        data.markGenerated(ContractInteriorSavedData.sharedKey(owner),5);
        assertFalse(data.chooseTerrain(ContractInteriorSavedData.sharedKey(owner),ContractInteriorTerrainTheme.SAKURA_GARDEN.id()));
        var session=new CompoundTag();session.putBoolean("shared",true);session.put("members",new ListTag());data.session(owner,session);
        var loaded=ContractInteriorSavedData.load(data.save(new CompoundTag(),null),null);
        assertEquals(legacy.index(),loaded.find(binding.toString()).index());
        assertEquals(2,loaded.find(binding.toString()).generatedStage());
        assertEquals(shared.index(),loaded.find(ContractInteriorSavedData.sharedKey(owner)).index());
        assertEquals(5,loaded.find(ContractInteriorSavedData.sharedKey(owner)).generatedStage());
        assertEquals(session,loaded.session(owner));
    }
    @Test void malformedRosterCannotMasqueradeAsEmpty(){
        var owner=UUID.randomUUID();var s=new CompoundTag();s.putBoolean("shared",true);var list=new ListTag();
        list.add(StringTag.valueOf("not a member"));s.put("members",list);
        assertFalse(NativeSharedInterior.validSession(owner,s));
    }
    @Test void duplicateMemberRejected(){
        var owner=UUID.randomUUID();var s=new CompoundTag();s.putBoolean("shared",true);var list=new ListTag();
        var m=new CompoundTag();m.putUUID("maid",UUID.randomUUID());m.putUUID("binding",UUID.randomUUID());m.putUUID("ticket",UUID.randomUUID());m.putString("origin","");
        list.add(m);list.add(m.copy());s.put("members",list);
        assertFalse(NativeSharedInterior.validSession(owner,s));
    }
}
