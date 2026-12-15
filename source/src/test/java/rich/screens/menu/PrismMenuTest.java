package rich.screens.menu;

import org.junit.Test;
import static org.junit.Assert.*;

public class PrismMenuTest {
    @Test public void smallWindowRetainsButtonHitTargets() {
        for (int w : new int[]{240, 403, 960, 1720}) {
            int h = w*9/16;
            var pose = PrismMenu.layout(w,h);
            assertTrue(pose.scale() > 0 && pose.scale() <= 1);
            assertTrue(pose.x(w*.5f-203) >= 0);
            assertTrue(pose.y(h*.5f+91) < h);
            for (int i = -2; i <= 2; i++) {
                float x = w*.5f+i*62, y = h*.5f+52;
                assertEquals(x,pose.localX(pose.x(x)),.001);
                assertEquals(y,pose.localY(pose.y(y)),.001);
            }
        }
    }
}
