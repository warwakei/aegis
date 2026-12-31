package rich.command;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import rich.util.render.GlassTheme;
import java.util.Locale;
import java.util.regex.Pattern;

public final class SetOptions {
    private SetOptions() {}
    public static volatile boolean dropdown, rtGui, rtHud, rtInterface;
    public static volatile boolean liveGlass = true;
    public static volatile String start = "", end = "";
    private static final Pattern AFFIX = Pattern.compile(
            "(?is)^\\s*chat\\s+(prefix|starter|start|messageStart|suffix|ender|end|messageEnding)(?:\\s(.*))?$");
    private static final Pattern SENDER = Pattern.compile(
            "^(?:\\([A-Za-zА-Яа-я]\\)\\s*)?(?:(?:\\[[^\\]]{1,40}\\]|❮[^❯]{1,40}❯|【[^】]{1,40}】)\\s*)*"
            + "(?:<([a-zA-Z0-9_]{1,16})>|([a-zA-Z0-9_]{1,16})\\s*(?:»|➜|→|➝|➟|➤|➠|➡|:|->))");

    public static String sender(String text) {
        var m = SENDER.matcher(text.replaceAll("(?i)§[0-9a-fk-orx]", "").stripLeading());
        return m.find() ? (m.group(1) != null ? m.group(1) : m.group(2)) : null;
    }

    public static String key(String value) {
        return value.replaceAll("[\\s_-]+", "").toLowerCase(Locale.ROOT);
    }

    public static Boolean state(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "on", "1", "enable", "true" -> true;
            case "off", "0", "disable", "false" -> false;
            default -> null;
        };
    }

    public static boolean theme(GlassTheme.Picker picker, String name) {
        String wanted = key(name);
        for (String item : picker.getList()) {
            if (key(item).equals(wanted)) {
                picker.selected(item);
                return true;
            }
        }
        return false;
    }

    public record Affix(boolean prefix, String text) {}
    public static Affix parse(String raw) {
        var m = AFFIX.matcher(raw);
        if (!m.matches()) return null;
        boolean prefix = switch (m.group(1).toLowerCase(Locale.ROOT)) {
            case "prefix", "starter", "start", "messagestart" -> true;
            default -> false;
        };
        return new Affix(prefix, m.group(2) == null ? "" : m.group(2));
    }

    public static JsonObject save() {
        JsonObject json = new JsonObject();
        json.addProperty("experimentalGui", dropdown);
        json.addProperty("rtGui", rtGui);
        json.addProperty("rtHud", rtHud);
        json.addProperty("rtInterface", rtInterface);
        json.addProperty("liveGlass", liveGlass);
        json.addProperty("chatStart", start);
        json.addProperty("chatEnd", end);
        return json;
    }

    public static void load(JsonElement data) {
        JsonObject json = data != null && data.isJsonObject() ? data.getAsJsonObject() : new JsonObject();
        boolean dxr = rich.util.render.RtGlass.supportedPlatform();
        rtGui = dxr && json.has("rtGui") && json.get("rtGui").getAsBoolean();
        rtHud = dxr && json.has("rtHud") && json.get("rtHud").getAsBoolean();
        rtInterface = dxr && (json.has("rtInterface") ? json.get("rtInterface").getAsBoolean() : rtGui && rtHud);
        liveGlass = !json.has("liveGlass") || json.get("liveGlass").getAsBoolean();
        if (rtGui || rtHud) rich.util.render.RtGlass.probe(false);
        dropdown = json.has("experimentalGui") && json.get("experimentalGui").getAsBoolean();
        start = json.has("chatStart") ? json.get("chatStart").getAsString() : "";
        end = json.has("chatEnd") ? json.get("chatEnd").getAsString() : "";
    }
}
