package rich.util.config.impl;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import rich.modules.impl.render.Hud;
import rich.modules.module.setting.Setting;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class InterfaceDefaults {
    private static final JsonObject DEFAULTS = read();
    private InterfaceDefaults() {}

    private static JsonObject read() {
        try (var stream = InterfaceDefaults.class.getResourceAsStream("/assets/rich/interface-065.json")) {
            if (stream == null) throw new FileNotFoundException("interface-065.json");
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void apply(JsonObject values, Setting setting) {
        if (values.has(setting.getName())) ConfigSerializer.deserializeSetting(setting, values.get(setting.getName()));
    }

    public static void gui(Iterable<Setting> settings) {
        for (Setting s : settings) apply(DEFAULTS.getAsJsonObject("gui"), s);
    }

    public static void hud(Hud hud) {
        var values = DEFAULTS.getAsJsonObject("hud");
        for (Setting s : hud.settings()) apply(values, s);
        // Registered after module construction.
        apply(values, hud.getHideFromKeybinds());
    }
}
