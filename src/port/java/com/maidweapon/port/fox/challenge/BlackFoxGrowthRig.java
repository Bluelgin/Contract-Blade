package com.maidweapon.port.fox.challenge;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoMesh;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Match existing cuboids, not two translucent copies of the fox. A single TLM mesh for each
 * moving part is reused on the render thread. Samples are absolute: no previous frame, entity
 * state, or edits to either source model survive a call. */
final class BlackFoxGrowthRig {
    // Source order in author_fox.py. -1 means the loose mantle scale folds into its joint.
    private static final int[] CROWN = {0,1,2,3, -1,-1,-1,-1, 4,5,6,7, -1,-1,-1,-1, 8,9,10};
    private static final int[] ARM = {0,1, -1,-1,-1,-1,-1, 2,3,4,5, -1,-1};
    private final Map<String, Joint> joints = new HashMap<>();

    BlackFoxGrowthRig(AnimatedGeoModel mantle, AnimatedGeoModel beast) {
        for (var shell : mantle.bones().values()) {
            String name = shell.getName();
            var end = beast.bones().get(name);
            if (end == null || name.equals("root") || name.equals("withers")) continue;
            int[] order = switch (name) {
                case "diadem" -> CROWN;
                case "fore_l", "fore_r" -> ARM;
                default -> null;
            };
            var src = shell.geoBone();
            var dst = end.geoBone();
            int n = src.cubes().getCubeCount();
            if (order == null ? n != dst.cubes().getCubeCount() :
                    n != order.length || dst.cubes().getCubeCount() != java.util.Arrays.stream(order).max().orElse(-1)+1) continue;
            joints.put(name, new Joint(src, dst, order, workspace(src)));
        }
    }

    AnimatedGeoBone sample(AnimatedGeoBone shell, float amount) {
        var joint = joints.get(shell.getName());
        return joint == null || amount <= 0 ? shell : joint.at(amount);
    }

    private static Vector3f[] vectors(int n) {
        var result = new Vector3f[n];
        for (int i = 0; i < n; i++) result[i] = new Vector3f();
        return result;
    }

    private static AnimatedGeoBone workspace(GeoBone src) {
        var s = src.cubes();
        int n = s.getCubeCount();
        int[] faces = new int[n];
        float[] u0 = new float[n*6], v0 = new float[n*6], u1 = new float[n*6], v1 = new float[n*6];
        for (int i = 0; i < n; i++) {
            faces[i] = s.faces(i);
            for (int side = 0; side < 6; side++) {
                int j = i*6+side;
                u0[j] = s.u0(i,side); v0[j] = s.v0(i,side);
                u1[j] = s.u1(i,side); v1[j] = s.v1(i,side);
            }
        }
        var mesh = new GeoMesh(n, faces, vectors(n), vectors(n), vectors(n), vectors(n), u0,v0,u1,v1);
        return new AnimatedGeoBone(new GeoBone(List.of(), src.name(), new Vector3f(src.pivot()),
                new Vector3f(), mesh, false, 0d, false, false), null);
    }

    private record Joint(GeoBone start, GeoBone end, int[] order, AnimatedGeoBone work) {
        AnimatedGeoBone at(float t) {
            var result = work.geoBone();
            start.pivot().lerp(end.pivot(), t, result.pivot());
            var a = start.cubes();
            var b = end.cubes();
            var c = result.cubes();
            for (int i = 0; i < a.getCubeCount(); i++) {
                int j = order == null ? i : order[i];
                if (j < 0) {
                    float k = Math.max(.001f,1-t);
                    c.position(i).set(end.pivot()).mul(1/16f);
                    a.position(i).lerp(c.position(i),t,c.position(i));
                    a.dx(i).mul(k,c.dx(i)); a.dy(i).mul(k,c.dy(i)); a.dz(i).mul(k,c.dz(i));
                } else {
                    a.position(i).lerp(b.position(j),t,c.position(i));
                    a.dx(i).lerp(b.dx(j),t,c.dx(i));
                    a.dy(i).lerp(b.dy(j),t,c.dy(i));
                    a.dz(i).lerp(b.dz(j),t,c.dz(i));
                }
            }
            return work;
        }
    }
}
