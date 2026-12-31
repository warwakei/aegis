package rich.util.render;

import org.junit.Test;
import static org.junit.Assert.*;

public class RtGlassTest {
    @Test public void importedWindowsProfilesFallBackWithoutStartingNativeProbe() {
        String os = System.getProperty("os.name");
        String arch = System.getProperty("os.arch");
        var before = rich.command.SetOptions.save();
        try {
            var profile = new com.google.gson.JsonObject();
            for (String flag : new String[] {"rtGui", "rtHud", "rtInterface", "experimentalGui"})
                profile.addProperty(flag, true);
            for (String system : new String[] {"Linux", "Mac OS X", "Darwin"}) {
                System.setProperty("os.name", system);
                assertFalse(RtGlass.supportedPlatform());
                rich.command.SetOptions.load(profile);
                assertTrue(rich.command.SetOptions.dropdown);
                assertFalse(rich.command.SetOptions.rtGui);
                assertFalse(rich.command.SetOptions.rtHud);
                assertFalse(rich.command.SetOptions.rtInterface);
                assertTrue(RtGlass.probe(true).isDone());
                assertFalse(RtGlass.available());
            }
            System.setProperty("os.name", "Windows 11");
            System.setProperty("os.arch", "amd64");
            assertTrue(RtGlass.supportedPlatform());
        } finally {
            System.setProperty("os.name", os);
            System.setProperty("os.arch", arch);
            rich.command.SetOptions.load(before);
        }
    }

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
