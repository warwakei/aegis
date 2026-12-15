package rich.screens.hud;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandPlaybackTest {
    @Test public void seekAndRemainingTimeStayInBounds() {
        var play = new IslandPlayback();
        play.update(61.5,3661);
        assertEquals("1:01",play.elapsed());
        assertEquals("1:01:01",play.length());
        play.toggleRemaining();
        assertEquals("-1:00:00",play.length());
        assertEquals(61.5/3661,play.fraction(),.00001);
        play.update(4000,3661);
        assertEquals(1,play.fraction(),0);
        assertEquals("-0:00",play.length());
        play.update(-100,150);
        assertEquals(0,play.fraction(),0);
        assertEquals("-2:30",play.length());
    }

    @Test public void noFakeProgressWhenDurationIsUnavailable() {
        var play = new IslandPlayback();
        play.update(125,Double.NaN);
        assertFalse(play.known());
        assertEquals("2:05",play.elapsed());
        assertEquals("--:--",play.length());
        assertEquals(0,play.fraction(),0);
        play.toggleRemaining();
        play.update(Double.NaN,90);
        assertTrue(play.known());
        assertEquals("0:00",play.elapsed());
        assertEquals("1:30",play.length());
    }

    @Test public void transportHitAreasRespectGapsAndTimeline() {
        int y = IslandPlayback.BUTTON_Y, step = IslandPlayback.BUTTON_STEP;
        assertEquals(IslandPlayback.PREVIOUS,IslandPlayback.button(-step,y));
        assertEquals(IslandPlayback.PLAY_PAUSE,IslandPlayback.button(0,y));
        assertEquals(IslandPlayback.NEXT,IslandPlayback.button(step,y));
        assertEquals(-1,IslandPlayback.button(step*.5,y));
        assertEquals(-1,IslandPlayback.button(0,45));
        assertEquals(-1,IslandPlayback.button(-step,80));
    }
}
