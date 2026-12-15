package rich.util.render;

import org.junit.Test;
import static org.junit.Assert.*;

public class GlassBudgetTest {
    private static final double BASE = 1000.0/285;
    private static final int HUD = 100000;

    private static GlassBudget run(double base, int pixels, double workerAt100k) {
        GlassBudget b = new GlassBudget();
        for (int i=0; i<300; i++) tick(b,base,pixels,workerAt100k);
        return b;
    }

    private static void tick(GlassBudget b,double base,int pixels,double workerAt100k) {
        int n = b.pixels();
        double cost = workerAt100k * n/HUD * (2+b.bounces())/4;
        if (n > 0) b.sample(n,cost,.05);
        b.frame(base + (n > 0 ? cost+.05 : 0),pixels);
        assertTrue(b.pixels() >= 0 && b.pixels() <= Math.min(pixels,GlassTiles.CAP));
        assertTrue(b.bounces() >= 2 && b.bounces() <= 4);
    }

    @Test public void coldStartUsesMedianAndThenFullResolution() {
        GlassBudget b = new GlassBudget();
        for (int i=0;i<10;i++) {
            b.frame(i==4 ? 72 : BASE,HUD);
            assertEquals(0,b.pixels());
        }
        for (int i=0;i<240;i++) tick(b,BASE,HUD,.6);
        assertEquals(BASE,b.baselineMs(),.001);
        assertEquals(HUD,b.pixels());
        assertTrue(b.bounces() >= 3);
    }

    @Test public void highFpsNeedsTighterBudgetForSameLoss() {
        GlassBudget fast = run(2,HUD,.6);
        GlassBudget slow = run(16,HUD,.6);
        assertTrue(fast.pixels() > 0 && fast.pixels() < HUD);
        assertEquals(2,fast.bounces());
        assertTrue(500 - 1000/(2.05 + .6*fast.pixels()/HUD) < 120);
        assertEquals(HUD,slow.pixels());
        assertEquals(4,slow.bounces());
    }

    @Test public void oneStallOrBadSampleDoesNotCollapseQuality() {
        GlassBudget b = run(BASE,HUD,.6);
        b.sample(HUD,Double.NaN,.1);
        b.sample(HUD,42,1.3);
        b.frame(55,HUD);
        for (int i=0;i<30;i++) tick(b,BASE,HUD,.6);
        assertEquals(HUD,b.pixels());
        assertEquals(BASE,b.baselineMs(),.001);
    }

    @Test public void unexpectedFrameLossForcesLutAndThenRecovers() {
        GlassBudget b = run(BASE,HUD,.6);
        for (int i=0;i<3;i++) b.frame(6,HUD);
        assertEquals(0,b.pixels());
        for (int i=0;i<50;i++) tick(b,BASE,HUD,.6);
        assertTrue(b.pixels() > 0 && b.pixels() < HUD);
        for (int i=0;i<500;i++) tick(b,BASE,HUD,.6);
        assertEquals(HUD,b.pixels());
    }

    @Test public void overloadedWorkerStopsAndRetriesLater() {
        GlassBudget b = run(BASE,HUD,.6);
        for (int i=0;i<10;i++) {
            b.sample(b.pixels(),50,1);
            b.frame(BASE,HUD);
        }
        assertEquals(0,b.pixels());
        for (int i=0;i<800;i++) tick(b,BASE,HUD,.5);
        assertEquals(HUD,b.pixels());
    }

    @Test public void timingJitterDoesNotRatchetBaselineDown() {
        GlassBudget b = run(BASE,HUD,.2);
        for (int i=0;i<1000;i++) {
            double ms = i%2==0 ? BASE-.55 : BASE+.55;
            tick(b,ms,HUD,.2);
            assertEquals(HUD,b.pixels());
        }
        assertEquals(BASE,b.baselineMs(),.001);
    }

    @Test public void fasterSceneReducesTheBudget() {
        GlassBudget b = run(16,HUD,.6);
        for (int i=0;i<300;i++) tick(b,2,HUD,.6);
        assertEquals(2,b.baselineMs(),.001);
        assertTrue(b.pixels() > 0 && b.pixels() < HUD);
    }

    @Test public void sevenFullHeightColumnsStayInBudget() {
        int pixels=7*213*558;
        for (double ms : new double[]{.12,.22,.35,.55}) {
            GlassBudget b = run(BASE,pixels,ms);
            assertTrue(b.pixels()>0);
            double frame = BASE + .05 + b.pixels()*ms/HUD*(2+b.bounces())/4;
            assertTrue(1000/frame >= 165);
        }
    }

    @Test public void tinyPanelDoesNotBlockSubsequentHud() {
        GlassBudget b = run(BASE,640,.4);
        for (int i=0;i<8;i++) {
            b.sample(640,.16,.04);
            b.frame(BASE,640);
        }
        for (int i=0;i<300;i++) tick(b,BASE,HUD,.45);
        assertEquals(HUD,b.pixels());
    }

    @Test public void noPanelsAndCalibrationWindowsNeverDispatch() {
        GlassBudget b = run(16,Integer.MAX_VALUE,.15);
        assertEquals(GlassTiles.CAP,b.pixels());
        int skipped = 0;
        for (int i=0;i<1250;i++) {
            tick(b,16,Integer.MAX_VALUE,.15);
            if (b.pixels() == 0) skipped++;
        }
        assertTrue(skipped > 0 && skipped <= 12);
        for (int i=0;i<30;i++) b.frame(16,0);
        assertEquals(0,b.pixels());
        b.frame(16,HUD);
        assertEquals(0,b.pixels());
    }
}
