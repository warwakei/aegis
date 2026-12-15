package rich.command;

import org.junit.Test;
import rich.util.render.GlassTheme;
import static org.junit.Assert.*;

public class SetOptionsTest {
    @Test public void literalText() {
        for (String alias : new String[]{"prefix","starter","start","messageStart","suffix","ender","end","messageEnding"}) {
            var affix = SetOptions.parse(" chat " + alias + "   Govno  <=  ");
            assertEquals("  Govno  <=  ", affix.text());
            assertEquals("prefix starter start messageStart".contains(alias), affix.prefix());
            assertEquals("", SetOptions.parse("chat " + alias).text());
        }
        assertNull(SetOptions.parse("chat ignore Steve"));
    }

    @Test public void variants() {
        for (String word : new String[]{"1","on","TRUE","enable"}) assertEquals(Boolean.TRUE, SetOptions.state(word));
        for (String word : new String[]{"0","off","false","DISABLE"}) assertEquals(Boolean.FALSE, SetOptions.state(word));
        assertNull(SetOptions.state("toggle"));
        var picker = new GlassTheme.Picker();
        assertTrue(SetOptions.theme(picker, "crimsonmoon"));
        assertEquals("Crimson Moon", picker.getSelected());
        assertFalse(SetOptions.theme(picker, "unknown"));
        assertEquals("Crimson Moon", picker.getSelected());
        assertEquals("funnygamemoneyfarm", SetOptions.key("FunnyGame MoneyFarm"));
    }

    @Test public void senderOnly() {
        assertEquals("Steve", SetOptions.sender("<Steve> alex"));
        assertEquals("Alex", SetOptions.sender("(G) ❮☛СПОНСОР☚❯ Alex → Steve"));
        assertEquals("Alex", SetOptions.sender("[VIP] Alex: Steve"));
        assertNull(SetOptions.sender("Я упомянул Steve"));
    }

    @Test public void persistence() {
        var before = SetOptions.save();
        try {
            SetOptions.start = " test  ";
            SetOptions.end = "  <= ";
            SetOptions.dropdown = true;
            SetOptions.liveGlass = false;
            var saved = SetOptions.save();
            SetOptions.load(null);
            assertFalse(SetOptions.dropdown);
            assertTrue(SetOptions.liveGlass);
            SetOptions.load(saved);
            assertTrue(SetOptions.dropdown);
            assertFalse(SetOptions.liveGlass);
            assertEquals(" test  ", SetOptions.start);
            assertEquals("  <= ", SetOptions.end);
        } finally { SetOptions.load(before); }
    }
}
