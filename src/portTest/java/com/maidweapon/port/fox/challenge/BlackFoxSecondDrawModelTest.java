package com.maidweapon.port.fox.challenge;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.io.IOException;
import static com.maidweapon.port.fox.challenge.BlackFoxShadowPattern.*;
import static org.junit.jupiter.api.Assertions.*;

class BlackFoxSecondDrawModelTest {
    private static AnimatedGeoModel load(String form) throws IOException {
        String path = "/assets/maid_weapon/geo/second_draw_" + form + ".geo.json";
        try (var in = BlackFoxSecondDrawModelTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return BlackFoxSecondDrawModel.bake(in);
        }
    }

    @Test void nativeGeometryHasAllFacesAndInBoundsUvs() throws IOException {
        try (var input = getClass().getResourceAsStream("/assets/maid_weapon/textures/entity/second_draw_fox.png")) {
            assertNotNull(input);
            var atlas = ImageIO.read(input);
            assertEquals(128,atlas.getWidth());
            assertEquals(64,atlas.getHeight());
        }
        for (var rig : new AnimatedGeoModel[]{load("mantle"), load("void")}) {
            assertEquals(1,rig.topLevelBones().size());
            assertTrue(rig.bones().keySet().containsAll(java.util.List.of("jaw","skull","eyes","paw_l","paw_r")));
            int count = 0;
            for (var bone : rig.bones().values()) {
                var mesh = bone.geoBone().cubes();
                count += mesh.getCubeCount();
                for (int i=0; i<mesh.getCubeCount(); i++) {
                    assertEquals(63,mesh.faces(i) & 63);
                    assertTrue(mesh.position(i).isFinite());
                    for (int f=0; f<6; f++) {
                        for (float v : new float[]{mesh.u0(i,f),mesh.v0(i,f),mesh.u1(i,f),mesh.v1(i,f)})
                            assertTrue(Float.isFinite(v) && v>=0 && v<=1);
                    }
                }
            }
            assertTrue(count < 320 && count > 100);
        }
    }

    @Test void theMarkStaysOnTheServerAnchorAndDoesNotInheritJawRotation() throws IOException {
        var beast = load("void");
        var mark = beast.bones().get("breach").geoBone();
        assertEquals("root",mark.parent().name());
        assertEquals(0,mark.pivot().x/16,.001);
        assertEquals(MARK_Y,mark.pivot().y/16,.001);
        assertEquals(MARK_Z,mark.pivot().z/16,.001);
        assertFalse(load("mantle").bones().containsKey("breach"));
        assertNotNull(beast.bones().get("tail_m4"));
        for (int t=MARK_START; t<MARK_END; t++) {
            assertEquals(1,new BlackFoxSecondDrawModel.Frame(BREACH,t,0,true,0,0).exposed());
        }
        assertEquals(0,new BlackFoxSecondDrawModel.Frame(IDLE,5,0,true,0,0).exposed());
    }

    @Test void tipAndForepawsAreInsideTheContactVolumeEvenWithoutCameraFade() throws IOException {
        var beast = load("void");
        for (String part : new String[]{"skull","jaw","paw_l","paw_r"}) {
            var mesh = beast.bones().get(part).geoBone().cubes();
            float front = -99;
            for (int i=0; i<mesh.getCubeCount(); i++) {
                front = Math.max(front,mesh.position(i).z + Math.max(0,mesh.dx(i).z)
                        + Math.max(0,mesh.dy(i).z) + Math.max(0,mesh.dz(i).z));
            }
            assertTrue(front<1.825f && front>1.35f,part + ": " + front);
        }
        var onset = new BlackFoxSecondDrawModel.Frame(UNBOUND,61,0,false,0,0);
        assertEquals(0,onset.growth("eyes"));
        assertEquals(1,onset.growth("fore_l"));
    }

    @Test void mantleOwnsOneFrontUntilTheBackAndTailsHaveFormed() {
        for (int i=0; i<=BlackFoxVoidBeat.END*2; i++) {
            float age=i*.5f;
            var mantle=new BlackFoxSecondDrawModel.Frame(DEVOUR,age,100,false,0,0);
            var beast=new BlackFoxSecondDrawModel.Frame(DEVOUR,age,100,true,0,0);
            for (String bone : new String[]{"skull","fore_l","fore_r"}) {
                assertEquals(1,mantle.growth(bone)+beast.growth(bone));
                assertEquals(age<BlackFoxVoidBeat.LAND?1:0,mantle.growth(bone));
            }
            if (age<=BlackFoxVoidBeat.ROOT) assertEquals(0,beast.growth("spine"));
            if (age<=BlackFoxVoidBeat.LOWER) assertEquals(0,mantle.fold());
            for (int n=1; n<=4; n++)
                assertTrue(beast.growth("tail_m"+n)<=beast.growth("tail_m"+(n-1)));
            if (age>=BlackFoxVoidBeat.LAND) {
                assertEquals(1,beast.growth("tail_r4"));
                assertEquals(1,beast.growth("hind_l"));
                assertEquals(1,beast.growth("withers"));
            }
        }
    }

    @Test void grownCuboidsReachTheOriginalAdultMeshWithoutReplacingTheFace() throws IOException {
        var shell=load("mantle");
        var adult=load("void");
        var rig=new BlackFoxGrowthRig(shell,adult);
        for (String name : new String[]{"skull","jaw","eyes","diadem","ear_l","ear_r","fore_l","fore_r","paw_l","paw_r"}) {
            var first=shell.bones().get(name);
            var last=adult.bones().get(name);
            var a=first.geoBone().cubes();
            var b=last.geoBone().cubes();
            var saved=new org.joml.Vector3f(a.position(0));
            assertSame(first,rig.sample(first,0));
            var half=rig.sample(first,.5f).geoBone();
            assertEquals(0,new org.joml.Vector3f(saved).lerp(b.position(0),.5f)
                    .distance(half.cubes().position(0)),1e-5,name);
            var full=rig.sample(first,1).geoBone();
            assertEquals(0,full.pivot().distance(last.geoBone().pivot()),1e-5,name);
            var mesh=full.cubes();
            int next=0;
            for (int i=0; i<mesh.getCubeCount(); i++) {
                if (mesh.dx(i).length()<.002f) continue; // folded ornament
                assertEquals(0,mesh.position(i).distance(b.position(next)),1e-5,name);
                assertEquals(0,mesh.dx(i).distance(b.dx(next)),1e-5,name);
                assertEquals(0,mesh.dy(i).distance(b.dy(next)),1e-5,name);
                assertEquals(0,mesh.dz(i).distance(b.dz(next)),1e-5,name);
                next++;
            }
            assertEquals(b.getCubeCount(),next,name);
            assertEquals(saved,a.position(0),name);
            // A second camera/entity can sample an earlier age in the same render frame.
            assertEquals(0,new org.joml.Vector3f(saved).lerp(b.position(0),.25f)
                    .distance(rig.sample(first,.25f).geoBone().cubes().position(0)),1e-5,name);
        }
    }
}
