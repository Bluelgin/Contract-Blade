package com.maidweapon.port.mastery;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
class NativeEmblemCombatTest {
    @Test void defaultGrowthAndAffection(){
        assertEquals(0f,NativeEmblemCombat.bonus(1,384,-1,1,3,1,.25),.0001f);
        assertEquals(12f,NativeEmblemCombat.bonus(10,0,-1,1,3,1,.25),.0001f);
        assertEquals(15f,NativeEmblemCombat.bonus(10,384,-1,1,3,1,.25),.0001f);
    }
    @Test void overridesAndInvalidInputs(){
        assertEquals(2.5f,NativeEmblemCombat.bonus(1,384,2,1,3,1,.25),.0001f);
        assertEquals(0f,NativeEmblemCombat.bonus(10,-1,-1,1,3,1,.25),.0001f);
        assertEquals(0f,NativeEmblemCombat.bonus(11,384,-1,1,3,1,.25),.0001f);
    }
}
