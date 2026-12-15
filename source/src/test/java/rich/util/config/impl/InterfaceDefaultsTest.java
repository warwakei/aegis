package rich.util.config.impl;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;
import rich.modules.impl.render.Hud;
import rich.modules.module.setting.Setting;
import rich.screens.dropdown.DropdownAppearance;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class InterfaceDefaultsTest {
    @Test public void allVisualDefaultsRoundTrip() throws Exception {
        try (var in = new InputStreamReader(getClass().getResourceAsStream("/assets/rich/interface-065.json"), StandardCharsets.UTF_8)) {
            var defaults = JsonParser.parseReader(in).getAsJsonObject();
            Hud hud = new Hud();
            hud.settings(hud.getHideFromKeybinds());
            assertFalse(hud.experimental());
            assertFalse(defaults.getAsJsonObject("hud").has("Style"));
            assertEquals(49, defaults.getAsJsonObject("gui").size());
            assertEquals(53, defaults.getAsJsonObject("hud").size());
            compare(defaults.getAsJsonObject("gui"), DropdownAppearance.configSettings());
            compare(defaults.getAsJsonObject("hud"), hud.settings());
        }
    }

    @Test public void liveWidgetsCanBeDisabledAndRestoredIndependently() {
        Hud hud = new Hud();
        hud.profilePage.selected("Shaders");
        assertEquals(java.util.List.of("Dynamic Island"),hud.widgets.getSelected());
        hud.widgets.selected("Visualizer");
        hud.sensitivity.setValue(1.62f);
        hud.reducedMotion.setValue(true);
        hud.motionSpeed.setValue(170);
        hud.widgetScale.setValue(126);
        var copy = new Hud();
        copy.mode.selected("Experimental");
        for (Setting item : hud.live) {
            var value = ConfigSerializer.serializeSetting(item);
            assertNotNull(item.getName(),value);
            ConfigSerializer.deserializeSetting(copy.get(item.getName()),value);
        }
        assertTrue(copy.profilePage.isSelected("Shaders"));
        assertTrue(copy.reducedMotion.isValue());
        assertEquals(170,copy.motionSpeed.getInt());
        assertEquals(126,copy.widgetScale.getInt());
        assertEquals(1.62f,copy.sensitivity.getValue(),.001);
        assertFalse(copy.widgets.isSelected("Dynamic Island"));
        assertTrue(copy.widgets.isSelected("Visualizer"));
        assertFalse(copy.visibleInPanel(copy.islandAlerts));
        assertTrue(copy.visibleInPanel(copy.spectrum));
    }

    private void compare(JsonObject expected, Iterable<Setting> settings) {
        JsonObject actual = new JsonObject();
        for (Setting s : settings) {
            var value = ConfigSerializer.serializeSetting(s);
            if (value != null) actual.add(s.getName(), value);
        }
        for (var entry : expected.entrySet())
            assertEquals(entry.getKey(), entry.getValue().toString(), actual.get(entry.getKey()).toString());
    }
}
