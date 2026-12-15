package rich.util.render;

import org.junit.Test;
import static org.junit.Assert.*;

public class UiPoseTest {
    @Test public void nestedScaleAndPointerAreInverses() {
        var outer = UiPose.around(400,200,1.4f,30,10,.5f);
        var inner = UiPose.around(25,70,.85f,-15,2,.75f);
        try (var a=outer.push(); var b=inner.push()) {
            var result=UiPose.current();
            assertEquals(54,result.localX(outer.x(inner.x(54))),.0001);
            assertEquals(72,result.localY(outer.y(inner.y(72))),.0001);
            assertEquals(0x60112233,result.color(0xff112233));
            int[] palette={0xff112233};
            assertEquals(0x60112233,result.colors(palette)[0]);
            assertEquals(0xff112233,palette[0]);
        }
        assertSame(UiPose.IDENTITY,UiPose.current());
    }

    @Test public void scalingAtScreenEdgeKeepsTheSameLocalGrabPoint() {
        var pose = UiPose.around(910,508,1.4f,0,0,1).within(910,508,50,32,960,540);
        assertEquals(960,pose.x(960),.001);
        assertEquals(540,pose.y(540),.001);
        assertEquals(920,pose.localX(904),.001);
        assertEquals(518,pose.localY(509.2),.001);
        var oversized = pose.within(910,508,50,32,30,20);
        assertEquals(0,oversized.x(910),.001);
        assertEquals(0,oversized.y(508),.001);
    }

    @Test public void exceptionsDoNotLeakOpacityToNextWidget() {
        try (var a=UiPose.fade(.2f)) {
            try (var b=UiPose.fade(.1f)) {
                throw new IllegalStateException();
            } catch (IllegalStateException expected) {
                assertEquals(.2f,UiPose.current().opacity(),0);
            }
        }
        assertSame(UiPose.IDENTITY,UiPose.current());
    }
}
