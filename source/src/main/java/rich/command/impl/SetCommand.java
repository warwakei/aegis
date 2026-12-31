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

    @Override public List<String> getLongDesc() {
        boolean dxr = RtGlass.supportedPlatform();
        return List.of("set status · set themes [поиск]" + (dxr ? " · set rt status|profile|live" : ""),
                "set variant gui|hud|interface 065d|065e|" + (dxr ? "065e_rt|" : "") + "etheme <тема>",
                "set function <модуль> [status|toggle|on|off] · сокращение fn",
                "set favorite <модуль> [status|toggle|on|off]",
                "set option <модуль> <ключ> [значение] · ключи в inspect",
                "Для списка с несколькими значениями — +пункт или -пункт. Подсказки по Tab",
                "set chat prefix|suffix [текст] · set chat clear · set chat ignore|unignore <ник>",
                "set cp <префикс> · set notify <ник>");
    }

    private void usage() {
        String cmd = CommandManager.getInstance().getPrefix() + "set ";
        logDirect(cmd + "variant <gui|hud|interface> <065e|" + (RtGlass.available() ? "065e_rt|" : "") + "065d|etheme название>");
        if (SetOptions.rtGui || SetOptions.rtHud) logDirect(cmd + "rt <status|live|profile>");
        logDirect(cmd + "function <модуль> [on|off|toggle|status] · notify <ник> · cp <символ>");
        logDirect(cmd + "option <модуль> <ключ> [значение] · status · themes [поиск]");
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
                if (!RtGlass.supportedPlatform()) { logDirect("DXR доступен только на Windows x64."); return; }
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
            case "status" -> {
                var hud = Hud.getInstance();
                logDirect("GUI " + (!SetOptions.dropdown ? "065d" : SetOptions.rtGui ? "065e_rt" : "065e")
                        + " · HUD " + (!hud.experimental() ? "065d" : SetOptions.rtHud ? "065e_rt" : "065e")
                        + (hud.isState() ? "" : " (off)") + " · командный префикс " + manager.getPrefix());
                logDirect("Активных модулей " + ModulesCommand.all().stream().filter(ModuleStructure::isState).count()
                        + " · начало/конец чата " + SetOptions.start.length() + "/" + SetOptions.end.length() + " симв.");
            }
            case "themes" -> {
                String query = SetOptions.key(String.join("", Arrays.copyOfRange(a,1,a.length)));
                var themes = new GlassTheme.Picker().getList().stream().filter(t -> SetOptions.key(t).contains(query)).toList();
                logDirect(themes.isEmpty() ? "Совпадений нет" : String.join(", ", themes));
            }
            case "option", "opt" -> logDirect(InspectCommand.change(a));
            case "function", "fn" -> function(a);
            case "favorite", "fav" -> favorite(a);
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
        if (a.length < 2) { usage(); return; }
        String action = a[a.length-1];
        Boolean enabled = SetOptions.state(action);
        boolean toggle = action.equalsIgnoreCase("toggle");
        boolean explicit = a.length > 2 && (enabled != null || toggle || action.equalsIgnoreCase("status"));
        String id = String.join("", Arrays.copyOfRange(a,1,explicit ? a.length-1 : a.length));
        var m = ModulesCommand.find(id);
        if (m == null) { logDirect(ModulesCommand.missing(id), Formatting.RED); return; }
        if (explicit && toggle) m.switchState();
        else if (explicit && enabled != null && enabled != m.isState()) m.setState(enabled);
        logDirect(ModulesCommand.summary(m));
    }

    private void favorite(String[] a) {
        if (a.length < 2) { usage(); return; }
        String action = a[a.length - 1];
        Boolean enabled = SetOptions.state(action);
        boolean toggle = action.equalsIgnoreCase("toggle");
        boolean explicit = a.length > 2 && (enabled != null || toggle || action.equalsIgnoreCase("status"));
        String id = String.join("", Arrays.copyOfRange(a, 1, explicit ? a.length - 1 : a.length));
        var m = ModulesCommand.find(id);
        if (m == null) { logDirect(ModulesCommand.missing(id), Formatting.RED); return; }
        if (explicit && toggle) m.switchFavorite();
        else if (explicit && enabled != null) m.setFavorite(enabled);
        logDirect(ModulesCommand.summary(m) + (m.isFavorite() ? " · в избранном" : " · не в избранном"));
    }

    private void ignore(String[] a) {
        if (a.length == 2 && a[1].equalsIgnoreCase("clear")) {
            SetOptions.start = SetOptions.end = "";
            logDirect("Префикс и суффикс сообщений сброшены.");
            return;
        }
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
        if (rt && !RtGlass.supportedPlatform()) { logDirect("065e_rt доступен только на Windows x64. Выбери 065e."); return; }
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
        if (gui && hud) SetOptions.rtInterface = rt;
        else if (!rt) SetOptions.rtInterface = false;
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
            case 1 -> Stream.of("variant", "rt", "function", "fn", "favorite", "fav", "option", "opt", "status", "themes", "chat", "notify", "commandprefix", "cp");
            case 2 -> switch (a[0].toLowerCase(Locale.ROOT)) {
                case "rt" -> Stream.of("status", "live", "profile");
                case "variant" -> { RtGlass.probe(false); yield Stream.of("interface", "gui", "hud"); }
                case "function", "fn", "favorite", "fav", "option", "opt" -> ModulesCommand.names();
                case "chat" -> Stream.of("prefix", "suffix", "ignore", "unignore", "clear");
                default -> Stream.empty();
            };
            case 3 -> a[0].equalsIgnoreCase("variant") ? (RtGlass.available() ? Stream.of("065e", "065e_rt", "065d", "etheme") : Stream.of("065e", "065d", "etheme"))
                    : switch (a[0].toLowerCase(Locale.ROOT)) {
                        case "function","fn" -> Stream.of("on","off","toggle","status");
                        case "favorite","fav" -> Stream.of("on","off","toggle","status");
                        case "option","opt" -> InspectCommand.options(a[1],null);
                        default -> Stream.empty();
                    };
            case 4 -> a[0].equalsIgnoreCase("option") || a[0].equalsIgnoreCase("opt") ? InspectCommand.options(a[1],a[2])
                    : a[2].equalsIgnoreCase("etheme") ? new GlassTheme.Picker().getList().stream().map(SetOptions::key) : Stream.empty();
            default -> Stream.empty();
        };
        return values.filter(v -> RtGlass.supportedPlatform() || !v.equals("rt")).filter(v -> v.toLowerCase(Locale.ROOT).startsWith(partial));
    }
}
