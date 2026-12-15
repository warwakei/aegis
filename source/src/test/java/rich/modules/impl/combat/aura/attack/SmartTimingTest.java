package rich.modules.impl.combat.aura.attack;

import org.junit.Test;
import static org.junit.Assert.*;

public class SmartTimingTest {
    @Test public void walkJumpApexFallLand() {
        assertTrue(SmartTiming.ready(true, false, -0.08, 0));
        assertFalse(SmartTiming.ready(true, true, 0, 0));
        assertFalse(SmartTiming.ready(false, false, 0.42, 0));
        assertFalse(SmartTiming.ready(false, false, -0.02, 0));
        assertTrue(SmartTiming.ready(false, true, -0.09, 0.02));
        assertTrue(SmartTiming.ready(true, false, 0, 0));
    }
}
