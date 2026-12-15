package rich.screens.hud;

import org.junit.Test;
import java.util.regex.Pattern;
import static org.junit.Assert.*;

public class IslandTickerTest {
    private static final Pattern CHAR = Pattern.compile("\\X");

    private static void advance(IslandTicker page, String text, int width, double dt) {
        page.update(text,width,7,true,dt,s -> CHAR.matcher(s).results().count());
    }

    @Test public void wrapsAtWordsSlidesAndLoops() {
        var t = new IslandTicker();
        String name = "North Wind Reprise";
        advance(t,name,12,0);
        assertEquals("North Wind",t.current());
        advance(t,name,12,3.3);
        assertEquals("Reprise",t.current());
        assertEquals("North Wind",t.outgoing());
        assertTrue(t.blend()>0 && t.blend()<1);
        advance(t,name,12,.4);
        assertNull(t.outgoing());
        advance(t,name,12,2.8);
        assertEquals("North Wind",t.current());
    }

    @Test public void wholeGraphemesEvenWithoutSpaces() {
        var t = new IslandTicker();
        String name = "音楽👨‍👩‍👧‍👦か\u3099風";
        advance(t,name,2,0);
        assertEquals("音楽",t.current());
        advance(t,name,2,3.3);
        assertEquals("👨‍👩‍👧‍👦か\u3099",t.current());
        advance(t,name,2,3.3);
        assertEquals("風",t.current());
        advance(t,name,2,3.3);
        assertEquals("音楽",t.current());
    }

    @Test public void layoutAndMotionChangesDiscardStaleText() {
        var t = new IslandTicker();
        String name = "Oceanic Horizon";
        advance(t,name,7,0);
        advance(t,name,7,3.3);
        assertEquals("Horizon",t.current());
        advance(t,name,22,.1);
        assertEquals(name,t.current());
        assertNull(t.outgoing());
        t.update(name,7,7,false,100,String::length);
        assertEquals("Ocea...",t.current());
        t.update(name,7,7,false,100,String::length);
        assertEquals("Ocea...",t.current());
        advance(t,"Next",4,0);
        assertEquals("Next",t.current());
        advance(t,"Next",0,10);
        assertEquals("",t.current());
    }
}
