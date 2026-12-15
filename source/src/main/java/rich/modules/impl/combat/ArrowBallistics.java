package rich.modules.impl.combat;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Arrow flight through air in game ticks, matching vanilla's move, drag, gravity order. */
final class ArrowBallistics {
    static final double DRAG = (double) 0.99f;
    static final double GRAVITY = (double) 0.05f;
    static final int MAX_TICKS = 90;

    record Shot(Vec3d direction, double flightTicks) {}

    private ArrowBallistics() {}

    // Vanilla adds shooter movement once at release. The inherited component
    // decays with the arrow; do not keep advancing the shooter after launch.
    static Vec3d inheritance(Vec3d movement, boolean grounded, boolean crossbow) {
        if (crossbow) return Vec3d.ZERO;
        return grounded ? movement.multiply(1, 0, 1) : movement;
    }

    // During one tick both swept segments are linear. Intersect the expanding
    // sphere of reachable points with the target segment, including grazing roots.
    static List<Shot> solve(Vec3d delta, Vec3d inherited, Vec3d[] path, double speed) {
        List<Shot> shots = new ArrayList<>(2);
        double reach = 0, rate = speed;
        Vec3d drift = Vec3d.ZERO, momentum = inherited;
        for (int i = 0; i < MAX_TICKS; i++) {
            Vec3d p = delta.add(path[i]).subtract(drift);
            Vec3d v = path[i + 1].subtract(path[i]).subtract(momentum);
            double a = v.lengthSquared() - rate * rate;
            double b = p.dotProduct(v) - reach * rate;
            double c = p.lengthSquared() - reach * reach;
            double disc = b * b - a * c;
            if (Math.abs(a) < 1e-12) {
                if (Math.abs(b) > 1e-12) add(shots, p, v, i, -c / (2 * b));
            } else if (disc >= 0) {
                double q = -b - Math.copySign(Math.sqrt(disc), b);
                if (q != 0) {
                    add(shots, p, v, i, Math.min(q / a, c / q));
                    add(shots, p, v, i, Math.max(q / a, c / q));
                }
            }
            drift = drift.add(momentum);
            momentum = momentum.multiply(DRAG).add(0, -GRAVITY, 0);
            reach += rate;
            rate *= DRAG;
        }
        return shots;
    }

    private static void add(List<Shot> shots, Vec3d p, Vec3d v, int tick, double fraction) {
        if (!(fraction > 0 && fraction <= 1)) return;
        double time = tick + fraction;
        if (!shots.isEmpty() && time - shots.getLast().flightTicks() < 1e-7) return;
        shots.add(new Shot(p.add(v.multiply(fraction)).normalize(), time));
    }
}
