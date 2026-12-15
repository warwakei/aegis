package rich.util.sounds;

import org.junit.Test;
import static org.junit.Assert.*;

public class WindowsMediaTest {
    @Test public void decodesWinRtTimelineAndUnicode() {
        var fields = new String[]{"player","桜_空","Музыка","12500000","30000000","0"};
        var t = WindowsMedia.decode(fields,0);
        assertEquals("桜_空",t.title());
        assertEquals(2.25,t.seconds(1000000000L),.001);
        assertEquals(3,t.seconds(2000000000L),.001);
        fields[5]="1";
        var paused = WindowsMedia.decode(fields,0);
        assertTrue(t.sameSong(paused));
        assertEquals(1.25,paused.seconds(1000000000L),.001);
        fields[1]="";
        assertNull(WindowsMedia.decode(fields,0));
        assertNull(WindowsMedia.decode(null,0));
    }
}
