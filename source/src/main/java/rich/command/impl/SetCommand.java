package rich.command.impl;

import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import rich.Initialization;
import rich.command.Command;
import rich.util.render.RtGlass;
import rich.command.CommandManager;
import rich.command.SetOptions;
import rich.modules.impl.render.Hud;
import rich.modules.module.ModuleStructure;
import rich.screens.dropdown.DropdownAppearance;
import rich.util.config.impl.InterfaceDefaults;
import rich.util.config.impl.bind.BindConfig;
import rich.util.render.GlassTheme;
import rich.util.repository.ignore.IgnoreUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public final class SetCommand extends Command {
    public SetCommand() {
        super("set", "Варианты интерфейса, темы, функции, чат и уведомления");
    }

    private static List<ModuleStructure> modules() {
        return Initialization.getInstance().getManager().getModuleRepository().modules();
    }

    private void usage() {
        String cmd = CommandManager.getInstance().getPrefix() + "set ";
        logDirect(cmd + "variant <gui|hud|interface> <065e|" + (RtGlass.available() ? "065e_rt|" : "") + "065d|etheme название>");
        if (SetOptions.rtGui || SetOptions.rtHud) logDirect(cmd + "rt <status|live|profile>");
        logDirect(cmd + "function <модуль> <on|off> · notify <ник> · cp <символ>");
        logDirect(cmd + "chat <prefix|suffix> [текст] · chat <ignore|unignore> <ник>");
    }

    @Override public void execute(String label, String[] args) {
        raw(String.join(" ", args));
    }

    public void raw(String input) {
        var affix = SetOptions.parse(input);
        if (affix != null) {
            String text = affix.text();
            if (text.length() + (affix.prefix() ? SetOptions.end : SetOptions.start).length() >= 256
                    || text.chars().anyMatch(Character::isISOControl)) {
                logDirect("Слишком длинный текст или управляющие символы.", Formatting.RED);
                return;
            }
            if (affix.prefix()) SetOptions.start = text;
            else SetOptions.end = text;
            logDirect((affix.prefix() ? "Начало" : "Конец") + " сообщения: " + (text.isEmpty() ? "выключено" : "«" + text + "»"));
            return;
        }

        String[] a = input.strip().split("\\s+");
        var manager = CommandManager.getInstance();
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "variant" -> variant(a);
            case "rt" -> {
                if (a.length == 1 || a.length == 2 && a[1].equalsIgnoreCase("status")) {
                    var live = Initialization.getInstance().getManager().getRenderCore().getBlurPipeline().live;
                    logDirect(live.status());
                    String last = live.lastGui();
                    if (!last.isEmpty()) logDirect(last);
                } else if (a.length == 2 && (a[1].equalsIgnoreCase("profile") || a[1].equalsIgnoreCase("live"))) {
                    SetOptions.liveGlass = a[1].equalsIgnoreCase("live");
                    logDirect("065e_rt · " + (SetOptions.liveGlass ? "DXR Live" : "DXR Profile")
                            + (SetOptions.rtGui || SetOptions.rtHud ? "" : " (пресет выключен)"));
                } else usage();
            }
            case "function" -> function(a);
            case "chat" -> ignore(a);
            case "notify", "notifier", "notif", "scream", "joinnotifierservice" ->
                manager.getCommand("notify").execute("notify", Arrays.copyOfRange(a, 1, a.length));
            case "commandprefix", "chatcommandcontrolprefix", "cp", "cprefix" -> {
                if (a.length != 2 || a[1].startsWith("/")) {
                    logDirect("Укажи префикс длиной 1–3 символа. / занят командами сервера.");
                    return;
                }
                manager.getCommand("prefix").execute("prefix", new String[]{"set", a[1]});
            }
            default -> usage();
        }
    }

    private void function(String[] a) {
        Boolean enabled = a.length >= 3 ? SetOptions.state(a[a.length - 1]) : null;
        if (enabled == null) { usage(); return; }
        String id = SetOptions.key(String.join("", Arrays.copyOfRange(a, 1, a.length - 1)));
        for (var module : modules()) {
            if (!SetOptions.key(module.getName()).equals(id)) continue;
            if (module.isState() != enabled) module.setState(enabled);
            logDirect(module.getName() + (module.isState() ? " включён" : " выключен"));
            return;
        }
        logDirect("Модуль не найден: " + id, Formatting.RED);
    }

    private void ignore(String[] a) {
        if (a.length != 3 || !a[2].matches("[a-zA-Z0-9_]{1,16}")) { usage(); return; }
        switch (a[1].toLowerCase(Locale.ROOT)) {
            case "ignoring", "ignore", "delete", "del", "remove", "rm", "visualmessageremover" -> {
                IgnoreUtils.addIgnoreAndSave(a[2]);
                logDirect("Сообщения от " + a[2] + " скрыты.");
            }
            case "unignore" -> {
                IgnoreUtils.removeIgnoreAndSave(a[2]);
                logDirect("Сообщения от " + a[2] + " снова видны.");
            }
            default -> usage();
        }
    }

    private long variantRequest;

    private void variant(String[] a) {
        long request = ++variantRequest;
        if (a.length < 3) { usage(); return; }
        boolean both = a[1].equalsIgnoreCase("interface");
        boolean gui = both || a[1].equalsIgnoreCase("gui");
        boolean hud = both || a[1].equalsIgnoreCase("hud");
        if (!gui && !hud) { usage(); return; }
        Hud display = Hud.getInstance();
        if (a[2].equalsIgnoreCase("etheme") && a.length >= 4) {
            String name = String.join(" ", Arrays.copyOfRange(a, 3, a.length));
            var choices = new GlassTheme.Picker();
            if (!SetOptions.theme(choices, name)) {
                logDirect("Доступные темы: " + String.join(", ", choices.getList()));
                return;
            }
            if (gui) DropdownAppearance.theme(name);
            if (hud) display.palette.selected(choices.getSelected());
            logDirect(a[1] + " · " + choices.getSelected());
            return;
        }
        boolean rt = a[2].equalsIgnoreCase("065e_rt");
        if (rt && a.length == 3) {
            RtGlass.probe(true).thenRun(() -> net.minecraft.client.MinecraftClient.getInstance().execute(() -> {
                if (request != variantRequest) return;
                var profile = RtGlass.profile();
                if (profile == null) {
                    logDirect("Не найден совместимый адаптер RTX с DXR 1.1. Настройки сохранены без изменений.");
                    return;
                }
                applyVariant(a[1], gui, hud, display, true, true);
                logDirect("DXR · " + profile.adapter);
            }));
            return;
        }
        boolean experimental = a[2].equalsIgnoreCase("065e");
        if (a.length != 3 || !experimental && !a[2].equalsIgnoreCase("065d")) { usage(); return; }
        applyVariant(a[1], gui, hud, display, experimental, false);
    }

    private void applyVariant(String label, boolean gui, boolean hud, Hud display, boolean experimental, boolean rt) {
        if (gui) {
            SetOptions.rtGui = rt;
            if (experimental) {
                InterfaceDefaults.gui(DropdownAppearance.configSettings());
            }
            SetOptions.dropdown = experimental;
            BindConfig.getInstance().setKeyAndSave(GLFW.GLFW_KEY_RIGHT_SHIFT);
        }
        if (hud) {
            SetOptions.rtHud = rt;
            if (experimental) {
                InterfaceDefaults.hud(display);
            }
            display.mode.selected(experimental ? "Experimental" : "Classic");
            if (!display.isState()) display.setState(true);
        }
        logDirect(label + (experimental ? " · Experimental / Aurora" : " · Classic"));
    }

    @Override public Stream<String> tabComplete(String label, String[] a) {
        if (a.length == 0) return Stream.empty();
        String partial = a[a.length - 1].toLowerCase(Locale.ROOT);
        Stream<String> values = switch (a.length) {
            case 1 -> Stream.of("variant", "rt", "function", "chat", "notify", "commandprefix", "cp");
            case 2 -> switch (a[0].toLowerCase(Locale.ROOT)) {
                case "rt" -> Stream.of("status", "live", "profile");
                case "variant" -> { RtGlass.probe(false); yield Stream.of("interface", "gui", "hud"); }
                case "function" -> modules().stream().map(m -> m.getName().replace(" ", ""));
                case "chat" -> Stream.of("prefix", "suffix", "ignore", "unignore");
                default -> Stream.empty();
            };
            case 3 -> a[0].equalsIgnoreCase("variant") ? (RtGlass.available() ? Stream.of("065e", "065e_rt", "065d", "etheme") : Stream.of("065e", "065d", "etheme"))
                    : a[0].equalsIgnoreCase("function") ? Stream.of("on", "off") : Stream.empty();
            case 4 -> a[2].equalsIgnoreCase("etheme") ? new GlassTheme.Picker().getList().stream().map(SetOptions::key) : Stream.empty();
            default -> Stream.empty();
        };
        return values.filter(v -> v.toLowerCase(Locale.ROOT).startsWith(partial));
    }
}
