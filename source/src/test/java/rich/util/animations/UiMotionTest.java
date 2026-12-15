package rich.util.animations;

import org.junit.Test;
import static org.junit.Assert.*;

public class UiMotionTest {
    private float after100ms(int fps) {
        float v = 0;
        for (int i=0; i<fps/10; i++) v = UiMotion.follow(v,1,UiMotion.blend(1.0/fps,.066));
        return v;
    }

    @Test public void sameDurationAtDifferentRefreshRates() {
        assertEquals(after100ms(30),after100ms(240),.00001);
        assertEquals(1-Math.exp(-.1/.066),after100ms(60),.00001);
        assertEquals(0,UiMotion.blend(-.1,.066),0);
    }

    @Test public void tintKeepsIntermediateAlphaOnReversal() {
        var tint = new UiMotion.Tint();
        assertEquals(0,tint.step(0,.1f));
        assertEquals(0x80808080,tint.step(0xffffffff,.5f));
        assertEquals(0x40404040,tint.step(0,.5f));
        for (int n=0;n<40;n++) tint.step(0x01000001,.2f);
        assertEquals(0x01000001,tint.step(0x01000001,0));
    }

    @Test public void snapClearsPreviousLabelAndAnyLag() {
        var label = new UiMotion.Label();
        assertEquals(1,label.step("a",.1f),0);
        assertEquals(.25f,label.step("b",.25f),0);
        assertEquals("a",label.previous());
        assertEquals(1,label.step("c",1),0);
        assertNull(label.previous());
        assertEquals(42,UiMotion.follow(Float.NaN,42,.1f),0);
    }
}
