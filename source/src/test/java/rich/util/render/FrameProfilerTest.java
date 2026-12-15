package rich.util.render;

import org.junit.Test;
import static org.junit.Assert.*;

public class FrameProfilerTest {
    @Test public void frameTailIsNotTheAverage() {
        long[] times = new long[100];
        java.util.Arrays.fill(times,5_000_000L);
        times[98] = 18_000_000;
        times[99] = 83_000_000;
        assertEquals(5, FrameProfiler.percentile(times,.5),0);
        assertEquals(18, FrameProfiler.percentile(times,.99),0);
        assertEquals(83, FrameProfiler.percentile(times,1),0);
        assertEquals(0, FrameProfiler.percentile(new long[0],.99),0);
    }
}
