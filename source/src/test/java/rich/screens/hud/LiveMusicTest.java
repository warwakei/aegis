package rich.screens.hud;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveMusicTest {
    @Test public void zeroMusicHidesMinecraftButNotLocalFiles() {
        assertFalse(LiveMusic.includeGame(false, 0));
        assertTrue(LiveMusic.includeGame(false, .001));
        assertTrue(LiveMusic.includeGame(true, 0));
    }
    @Test public void windowsPlaybackWinsOverAmbientButNotWhenPaused() {
        assertFalse(LiveMusic.preferGame(true, false));
        assertTrue(LiveMusic.preferGame(true, true));
        assertFalse(LiveMusic.preferGame(false, true));
    }
}
