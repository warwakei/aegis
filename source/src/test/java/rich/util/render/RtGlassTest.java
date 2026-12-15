package rich.util.render;

import org.junit.Test;
import static org.junit.Assert.*;

public class RtGlassTest {
    @Test public void rejectsBrokenAndEmptyTables() {
        assertFalse(RtGlass.valid(new float[0]));
        float[] p = new float[512];
        assertFalse(RtGlass.valid(p));
        for (int i=0;i<128;i++) {
            p[4*i]=i/256f;
            p[4*i+1]=1;
            p[4*i+2]=.04f+i/256f;
        }
        assertTrue(RtGlass.valid(p));
        p[111]=Float.NaN;
        assertFalse(RtGlass.valid(p));
    }

    @Test public void oldProfilesDefaultToOrdinaryGlass() {
        var before=rich.command.SetOptions.save();
        try {
            rich.command.SetOptions.load(null);
            assertFalse(rich.command.SetOptions.rtGui);
            assertFalse(rich.command.SetOptions.rtHud);
            rich.command.SetOptions.rtGui=true;
            var saved=rich.command.SetOptions.save();
            assertTrue(saved.get("rtGui").getAsBoolean());
            assertFalse(saved.get("rtHud").getAsBoolean());
        } finally {
            rich.command.SetOptions.load(before);
        }
    }
}
