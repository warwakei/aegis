package rich.modules.impl.combat;

import net.minecraft.util.math.Vec3d;
import org.junit.Test;
import static org.junit.Assert.*;

public class ArrowPredictionTest {
    @Test public void verifyAgainstIndependentTickSimulation() {
        int checked = 0;
        for (double range : new double[]{8, 24, 48, 62})
        for (double speed : new double[]{1.9, 3, 3.15})
        for (double side : new double[]{-1.6, 0, 0.28, 1.4})
        for (double own : new double[]{-1.4, 0, 1.8}) {
            Vec3d initial = new Vec3d(range, -3, 0);
            Vec3d inherited = new Vec3d(0.3, -0.17, own);
            Vec3d[] path = new Vec3d[91];
            for (int i = 0; i <= 90; i++) path[i] = new Vec3d(0, side * 0.1 * i, side * i + 0.6 * Math.sin(i / 5.0));
            var solutions = ArrowBallistics.solve(initial, inherited, path, speed);
            if (speed >= 3 && Math.abs(own - side) < 1) assertFalse(solutions.isEmpty());
            for (var shot : solutions) {
                Vec3d position = Vec3d.ZERO;
                Vec3d v = shot.direction().multiply(speed).add(inherited);
                int whole = (int) shot.flightTicks();
                for (int i = 0; i < whole; i++) {
                    position = position.add(v);
                    v = v.multiply(0.99f).add(0, -0.05f, 0);
                }
                double t = shot.flightTicks() - whole;
                Vec3d target = initial.add(path[whole].lerp(path[Math.min(90, whole + 1)], t));
                assertEquals(0, position.add(v.multiply(t)).distanceTo(target), 1e-7);
                checked++;
            }
        }
        assertTrue(checked > 80);
    }

    @Test public void releaseUsesActualShooterMotion() {
        Vec3d boost = new Vec3d(2.2, -0.75, 1.1);
        assertEquals(boost, ArrowBallistics.inheritance(boost, false, false));
        assertEquals(0, ArrowBallistics.inheritance(boost, true, false).y, 0);
        assertEquals(Vec3d.ZERO, ArrowBallistics.inheritance(boost, false, true));
    }

    @Test public void movingAwayTooFast() {
        Vec3d[] path = new Vec3d[91];
        for (int i = 0; i <= 90; i++) path[i] = new Vec3d(4 * i, 0, 0);
        assertTrue(ArrowBallistics.solve(new Vec3d(10,0,0), Vec3d.ZERO, path, 3).isEmpty());
    }

    @Test public void historyStopsAndRejectsJumps() {
        TargetHistory h = new TargetHistory();
        Vec3d step = new Vec3d(0.28,0,0);
        for (int i = 0; i < 10; i++) h.sample(i, step.multiply(i), step, false);
        assertEquals(0.28, h.velocity().x, 1e-8);
        h.sample(10, step.multiply(9), Vec3d.ZERO, false);
        assertEquals(Vec3d.ZERO, h.velocity());
        h.sample(11, new Vec3d(100,0,0), new Vec3d(97,0,0), false);
        assertEquals(Vec3d.ZERO, h.velocity());
    }
}
