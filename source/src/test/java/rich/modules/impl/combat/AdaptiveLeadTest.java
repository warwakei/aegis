package rich.modules.impl.combat;

import net.minecraft.util.math.Vec3d;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptiveLeadTest {
    private static TargetHistory steady(double speed, boolean gliding) {
        TargetHistory h = new TargetHistory();
        Vec3d step = new Vec3d(speed, 0, 0);
        for (int i = 0; i <= 16; ++i) h.sample(i, step.multiply(i), step, gliding);
        return h;
    }

    @Test public void stableSpeedAndLongerHistoryIncreaseConfidence() {
        TargetHistory h = steady(.28, false);
        double fast = h.lead(1, .28, false, true);
        assertTrue(fast > .70);
        assertTrue(fast > h.lead(1, .28, true, true));
        assertTrue(fast > h.lead(45, .28, false, true));
        assertTrue(fast > steady(.06, false).lead(1, .28, false, true));
        assertTrue(fast > h.lead(1, .28, false, false));
        h.sample(17, new Vec3d(16 * .28 + .13, 0, 0), Vec3d.ZERO, false);
        assertTrue(h.lead(1, .28, false, true) < .56);
        assertTrue(h.velocity().x < .16);
    }

    @Test public void stoppingAndReversingDropStaleMotionImmediately() {
        TargetHistory h = steady(.25, false);
        h.sample(17, new Vec3d(3.75, 0, 0), Vec3d.ZERO, false);
        assertEquals(-.25, h.velocity().x, 1e-8);
        assertEquals(.39, h.lead(1, .25, false, true), 1e-8);
        h.sample(18, new Vec3d(3.75, .32, 0), Vec3d.ZERO, false);
        assertEquals(0, h.velocity().horizontalLength(), 1e-8);
        assertEquals(.32, h.velocity().y, 1e-8);
        assertEquals(0, h.acceleration().length(), 1e-8);
    }

    @Test public void gapsTeleportsAndGlideTransitionsResetConfidence() {
        TargetHistory h = steady(1.7, true);
        assertEquals(.72, h.lead(2, 1.5, false, false), 1e-8);
        h.sample(16, Vec3d.ZERO, Vec3d.ZERO, false);
        assertEquals(1.7, h.velocity().x, 1e-8);
        h.sample(17, new Vec3d(28, 0, 0), new Vec3d(.2, 0, 0), false);
        assertEquals(.2, h.velocity().x, 1e-8);
        assertEquals(.39, h.lead(1, .25, false, false), 1e-8);
        h.sample(21, new Vec3d(29, 0, 0), Vec3d.ZERO, false);
        assertEquals(Vec3d.ZERO, h.velocity());
        h.sample(22, new Vec3d(88, 0, 0), new Vec3d(59, 0, 0), false);
        assertEquals(Vec3d.ZERO, h.velocity());
    }

    @Test public void boundedAcrossSpeedAndDuration() {
        for (boolean glide : new boolean[]{true, false})
        for (double speed : new double[]{0, .01, .1, .22, .28, .45, 1.5, 3.2}) {
            TargetHistory h = steady(speed, glide);
            for (int tick = 1; tick <= ArrowBallistics.MAX_TICKS; tick++) {
                double lead = h.lead(tick, glide ? 1.5 : .28, false, true);
                assertTrue(lead >= .39 && lead <= .72);
            }
        }
    }

    @Test public void eightTickContinuationStopAndReversal() {
        TargetHistory h = steady(.28, false);
        double full = .28 * 8, adaptive = 0;
        for (int t = 1; t <= 8; ++t) adaptive += h.velocity().x * h.lead(t, .28, false, true);
        assertTrue(full - adaptive < .70);
        assertTrue(adaptive < full);
        for (double actual : new double[]{full, 0, -full}) {
            System.out.printf(java.util.Locale.ROOT, "end=%+.3f full error=%.3f adaptive error=%.3f%n",
                    actual, Math.abs(actual - full), Math.abs(actual - adaptive));
        }
    }
}
