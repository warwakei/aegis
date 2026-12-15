package rich.modules.impl.misc;

import org.junit.Test;
import static org.junit.Assert.*;

public class RankFrameTest {
    @Test public void recognizesDecorationsWithoutSwallowingChat() {
        for (String text : new String[]{"[спонсор]", "❮☛ СПОНСОР ☚❯", "【★спонсор★】", "« спонсор »",
                "⟨⁣спонсор⁣⟩", "❮$спонсор$❯", "[>спонсор<]"}) {
            int start = text.toLowerCase(java.util.Locale.ROOT).indexOf("спонсор");
            assertTrue(text, RankFrame.wraps(text, start, start + 7));
        }
        for (String text : new String[]{"спонсор", "[ник] спонсор [ник]", "ты спонсор?", "[он спонсор]"}) {
            int start = text.indexOf("спонсор");
            assertFalse(text, RankFrame.wraps(text, start, start + 7));
        }
    }
}
