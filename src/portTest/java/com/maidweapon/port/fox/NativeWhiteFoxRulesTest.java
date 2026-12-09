package com.maidweapon.port.fox;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NativeWhiteFoxRulesTest{
    @Test void forgeMilestonesAndNumericCurvesRemainIndependentOfFoxAwakening(){
        var white=WhiteFoxBlessingGrowth.fallback();
        var black=com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.fallback();
        String[] unlock={"guard","cleanse","heal","mobility","lantern","edge","resonance","domain","crisis","oath"};
        double[] guard={.06,.07,.08,.09,.10,.12,.14,.16,.18,.20};
        double[] core={.20,.35,.50,.70,.90,1.10,1.30,1.50,1.75,2};
        for(int level=1;level<=10;level++){
            var w=new WhiteFoxBlessingGrowth.Profile(white.resolve(level));
            for(int i=0;i<10;i++)assertEquals(i<level,w.has("blessing_"+unlock[i]),"white Lv"+level+" "+unlock[i]);
            assertEquals(.05*level,w.number("health_bonus"),1e-7);
            assertEquals(.03*level,w.number("attack_speed_bonus"),1e-7);
            assertEquals(100*(1-guard[level-1]),w.guardedDamage(100),1e-5);
            var b=new com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.Profile(black.resolve(level));
            assertEquals(core[level-1],b.number("weapon_attack_bonus",0),1e-7);
            assertEquals(1+core[level-1],b.number("core_damage_multiplier",0),1e-7);
        }
    }

    @Test void guardsAndCooldown(){
        var f=new WhiteFoxBlessingGrowth.Profile(WhiteFoxBlessingGrowth.fallback().resolve(10));
        assertEquals(80f,f.guardedDamage(100f),.0001f);
        var state=new WhiteFoxGuardRuntime();
        assertTrue(state.consume(WhiteFoxGuardRuntime.Action.GUARD,1,f.ticks("guard_cooldown")));
        assertFalse(state.consume(WhiteFoxGuardRuntime.Action.GUARD,2,f.ticks("guard_cooldown")));
        state.suspend();assertFalse(state.consume(WhiteFoxGuardRuntime.Action.GUARD,3,f.ticks("guard_cooldown")));
        for(int i=0;i<5;i++)assertFalse(state.hit(100+i*10,6,100,true));
        assertTrue(state.hit(150,6,100,true));
    }
}
