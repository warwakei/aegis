package rich.screens.hud;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandMotionTest {
    @Test public void profilerPagesSkipUnsupportedTimers() {
        assertEquals("CPU",PerformanceProfiler.nextPage("Events",true,true));
        assertEquals("Shaders",PerformanceProfiler.nextPage("CPU",true,true));
        assertEquals("Events",PerformanceProfiler.nextPage("Shaders",true,true));
        assertEquals("Shaders",PerformanceProfiler.nextPage("Events",false,true));
        assertEquals("Events",PerformanceProfiler.nextPage("CPU",true,false));
        assertEquals("Events",PerformanceProfiler.nextPage("Events",false,false));
    }

    @Test public void samePositionAtDifferentFrameRates() {
        IslandMotion slow = new IslandMotion(21), fast = new IslandMotion(21);
        for (int i=0;i<3;i++) {
            float a = slow.advance(76,1.0/30,false);
            float b = 0;
            for (int j=0;j<8;j++) b = fast.advance(76,1.0/240,false);
            assertEquals(a,b,.001);
        }
    }

    @Test public void interruptionAndReducedMotion() {
        IslandMotion spring = new IslandMotion(21);
        spring.advance(76,.055,false);
        for (int i=0;i<120;i++) {
            float height = spring.advance(29,1.0/60,false);
            assertTrue(height>20 && height<80);
        }
        assertEquals(29,spring.advance(29,.01,false),.001);
        assertEquals(21,spring.advance(21,.001,true),.001);
    }
}
