package rich.command.impl;

import java.util.*;
import java.util.stream.Stream;
import rich.Initialization;
import rich.command.*;
import rich.modules.module.ModuleStructure;
import rich.util.string.KeyHelper;

public final class ModulesCommand extends Command {
    public ModulesCommand() {
        super("modules", "Поиск модулей по имени, категории, состоянию и бинду", "mods", "ls");
    }

    static List<ModuleStructure> all() {
        return Initialization.getInstance().getManager().getModuleRepository().modules();
    }

    static Stream<String> names() {
        return all().stream().map(m -> m.getName().replace(" ", "")).sorted();
    }

    static ModuleStructure find(String name) {
        String key = SetOptions.key(name);
        return all().stream().filter(m -> SetOptions.key(m.getName()).equals(key)).findFirst().orElse(null);
    }

    static String missing(String name) {
        String closest = CommandManager.closest(SetOptions.key(name), names());
        return "Модуль не найден. " + (closest == null ? "Поиск — " + CommandManager.getInstance().getPrefix()
                + "modules <часть имени>" : "Возможно, " + closest + "?");
    }

    static String summary(ModuleStructure m) {
        return m.getName() + " · " + (m.isState() ? "on" : "off") + " · " + m.getCategory().getReadableName()
                + (m.getKey() == -1 ? "" : " · " + KeyHelper.getKeyName(m.getKey()))
                + (m.isFavorite() ? " ★" : "");
    }

    static int page(String arg) {
        try { return Integer.parseInt(arg); }
        catch (NumberFormatException ignored) { return 0; }
    }

    static void list(String title, List<String> rows, int page) {
        var chat = CommandManager.getInstance();
        int pages = Math.max(1, (rows.size()+7)/8);
        if (page < 1 || page > pages) { chat.sendError("Нужна страница от 1 до " + pages); return; }
        chat.sendMessage(title + " · " + rows.size() + " · " + page + "/" + pages);
        rows.stream().skip((page-1)*8L).limit(8).forEach(chat::sendMessage);
    }

    @Override public List<String> getLongDesc() {
        return List.of("modules [часть имени] [--on|--off] [--bound] [--fav] [@категория] [страница]",
                "Пример: modules @render --on 2 · короткие флаги -b и -f");
    }

    @Override public void execute(String label, String[] args) {
        Stream<ModuleStructure> results = all().stream();
        int page = 1;
        for (int i=0; i<args.length; i++) {
            String arg = args[i].toLowerCase(Locale.ROOT);
            if (i == args.length-1 && arg.matches("[0-9]+")) { page = page(arg); break; }
            switch (arg) {
                case "--on" -> results = results.filter(ModuleStructure::isState);
                case "--off" -> results = results.filter(m -> !m.isState());
                case "--bound", "-b" -> results = results.filter(m -> m.getKey() != -1);
                case "--fav", "-f" -> results = results.filter(ModuleStructure::isFavorite);
                default -> {
                    if (arg.startsWith("-")) { logDirect(getLongDesc().getFirst()); return; }
                    if (arg.startsWith("@")) results = results.filter(m -> m.getCategory().name().equalsIgnoreCase(arg.substring(1)));
                    else results = results.filter(m -> SetOptions.key(m.getName()).contains(SetOptions.key(arg)));
                }
            }
        }
        list("Модули", results.map(ModulesCommand::summary).sorted(String.CASE_INSENSITIVE_ORDER).toList(), page);
    }

    @Override public Stream<String> tabComplete(String label, String[] args) {
        String prefix = args.length == 0 ? "" : args[args.length-1].toLowerCase(Locale.ROOT);
        return Stream.concat(Stream.of("--on","--off","--bound","--fav"),
                all().stream().map(m -> "@" + m.getCategory().name().toLowerCase(Locale.ROOT)))
                .distinct().filter(s -> s.startsWith(prefix));
    }
}
