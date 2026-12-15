package rich.screens.hud;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveLabelTest {
    @Test public void fitsMusicWithoutSplittingClusters() {
        assertEquals("東京の夜", LiveLabel.fit("東京の夜",4,String::length));
        assertEquals("東京...", LiveLabel.fit("東京の夜に聴く",5,String::length));
        assertEquals("A...", LiveLabel.fit("AがBCDEF",5,String::length));
        assertEquals("", LiveLabel.fit("東京の夜",2,String::length));
    }

    @Test public void clockAndFpsHaveGlyphs() throws Exception {
        try (var stream=getClass().getResourceAsStream("/assets/rich/fonts/regularnew.json")) {
            var json=com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            var glyphs=new java.util.HashSet<Integer>();
            for (var item:json.getAsJsonObject().getAsJsonArray("glyphs"))
                glyphs.add(item.getAsJsonObject().get("unicode").getAsInt());
            assertTrue("0123456789 FPS:.-".codePoints().allMatch(glyphs::contains));
        }
    }
}
