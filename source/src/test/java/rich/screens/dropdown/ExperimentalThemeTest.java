package rich.screens.dropdown;

import org.junit.Test;
import rich.modules.impl.render.Hud;
import rich.modules.module.setting.implement.GroupSetting;
import rich.util.render.GlassTheme;
import static org.junit.Assert.*;

public class ExperimentalThemeTest {
    @Test public void menuRowsSelectEveryPresetAndSkipHeadings() {
        var picker = new GlassTheme.Picker();
        assertEquals(27, GlassTheme.ALL.size());
        int selected = 0;
        for (int y = 0; y < ThemeMenu.HEIGHT; y += 12) {
            if (ThemeMenu.select(picker, y + 6))
                assertEquals(picker.getList().get(selected++), picker.getSelected());
        }
        assertEquals(28, selected);
        assertFalse(ThemeMenu.select(picker, ThemeMenu.HEIGHT));
    }

    @Test public void hudAndGuiAreIndependentAndClassicRestoresControls() {
        Hud hud = new Hud();
        hud.mode.selected("Experimental");
        hud.widgets.selected("Performance Profiler");
        var gui = DropdownAppearance.INSTANCE;
        var section = new ExperimentalSection(hud);
        GroupSetting live = (GroupSetting)section.get("Live HUD");
        assertTrue(live.getSubSettings().contains(hud.widgets));
        assertFalse(((GroupSetting)section.get("Appearance")).getSubSettings().contains(hud.widgets));
        section.toggle(live);
        assertTrue(live.isValue());
        assertTrue(section.visible(hud.profilePage));
        int original = hud.panelColor();
        hud.palette.selected("Cloud");
        assertTrue(gui.palette.isSelected("Aurora"));
        assertTrue(section.available());
        assertNotEquals(original, hud.panelColor());
        assertFalse(section.visible(hud.glassTint));
        assertFalse(hud.interfaceSettings.isVisible());
        assertTrue(section.visible(hud.interfaceSettings));
        assertTrue(hud.mode.isVisible());
        assertTrue(section.visible(hud.glass.quality));
        assertFalse(hud.glass.quality.isVisible());
        hud.palette.selected("Custom");
        assertEquals(hud.glassTint.getColor(), hud.panelColor());
        assertTrue(section.visible(hud.glassTint));
        section.toggle((GroupSetting) section.get("Theme"));
        assertTrue(((GroupSetting) section.get("Theme")).isValue());
        hud.mode.selected("Classic");
        assertFalse(section.available());
        assertTrue(hud.interfaceSettings.isVisible());
        assertFalse(hud.palette.isVisible());
    }
}
