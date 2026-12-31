package rich.command.impl;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import rich.command.Command;
import rich.command.CommandManager;
import rich.command.helpers.Paginator;
import rich.command.helpers.TabCompleteHelper;
import rich.util.config.ConfigSystem;
import rich.util.config.impl.ConfigPath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static rich.command.impl.HelpCommand.getLine;

public class ConfigCommand extends Command {

    public ConfigCommand() {
        super("config", "Управление конфигурациями", "cfg");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();

        String arg = args.length > 0 ? args[0].toLowerCase(Locale.US) : "list";

        switch (arg) {
            case "verify", "check" -> verify(args);
            case "load" -> {
                if (args.length < 2) {
                    logDirect("Использование: config load <name>", Formatting.RED);
                    return;
                }
                String name = args[1];
                Path configFile = ConfigPath.getConfigFile(name);

                if (Files.exists(configFile)) {
                    try {
                        if (ConfigSystem.getInstance().load(name)) {
                            logDirect(String.format("§aКонфигурация §f%s§a загружена!", name));
                        } else {
                            logDirect("§cНе удалось загрузить конфигурацию!", Formatting.RED);
                        }
                    } catch (Exception e) {
                        logDirect(String.format("§cОшибка при загрузке конфига! %s", e.getMessage()), Formatting.RED);
                    }
                } else {
                    logDirect(String.format("§cКонфигурация §f%s§c не найдена!", name), Formatting.RED);
                }
            }
            case "save" -> {
                if (args.length < 2) {
                    if (ConfigSystem.getInstance().save()) {
                        logDirect("§aКонфигурация сохранена в §fautoconfig.aegisconfig§a!");
                    } else {
                        logDirect("§cНе удалось сохранить конфигурацию!", Formatting.RED);
                    }
                    return;
                }
                String name = args[1];
                try {
                    if (ConfigSystem.getInstance().save(name)) {
                        logDirect(String.format("§aКонфигурация §f%s§a сохранена!", name));
                    } else {
                        logDirect("§cНе удалось сохранить конфигурацию!", Formatting.RED);
                    }
                } catch (Exception e) {
                    logDirect(String.format("§cОшибка при сохранении конфига! %s", e.getMessage()), Formatting.RED);
                }
            }
            case "list" -> {
                int page = 1;
                if (args.length > 1) {
                    try {
                        page = Integer.parseInt(args[1]);
                    } catch (NumberFormatException ignored) {}
                }

                List<String> configs = getConfigs();

                if (configs.isEmpty()) {
                    logDirect("§cКонфигурации не найдены!", Formatting.RED);
                    return;
                }

                Paginator<String> paginator = new Paginator<>(configs);
                paginator.setPage(page);

                paginator.display(
                        () -> {
                            logDirectRaw(Text.literal(getLine()));
                            logDirect("§f§lСПИСОК КОНФИГОВ");
                            logDirectRaw(Text.literal(getLine()));
                        },
                        config -> {
                            MutableText namesComponent = Text.literal("  §b● §f" + config);

                            MutableText hoverText = Text.literal("§7Нажмите чтобы загрузить конфиг §f" + config);
                            String loadCommand = manager.getPrefix() + "config load " + config;

                            namesComponent.setStyle(namesComponent.getStyle()
                                    .withHoverEvent(new HoverEvent.ShowText(hoverText))
                                    .withClickEvent(new ClickEvent.RunCommand(loadCommand)));

                            return namesComponent;
                        },
                        manager.getPrefix() + label + " list"
                );
            }
            case "dir" -> {
                try {
                    Path configDir = ConfigPath.getConfigDirectory();
                    String os = System.getProperty("os.name").toLowerCase();

                    ProcessBuilder pb;
                    if (os.startsWith("windows")) {
                        pb = new ProcessBuilder("explorer", configDir.toAbsolutePath().toString());
                    } else if (os.contains("mac") || os.contains("darwin")) {
                        pb = new ProcessBuilder("open", configDir.toAbsolutePath().toString());
                    } else {
                        pb = new ProcessBuilder("xdg-open", configDir.toAbsolutePath().toString());
                    }
                    pb.start();
                    logDirect("§aПапка с конфигурациями открыта!");
                } catch (IOException e) {
                    logDirect("§cПапка с конфигурациями не найдена! " + e.getMessage(), Formatting.RED);
                }
            }
            default -> {
                logDirectRaw(Text.literal(getLine()));
                logDirect("§f§lИСПОЛЬЗОВАНИЕ");
                logDirectRaw(Text.literal(getLine()));
                logDirect("§7> config load <name> §8- §fЗагружает конфиг.");
                logDirect("§7> config save <name> §8- §fСохраняет конфиг.");
                logDirect("§7> config list §8- §fВозвращает список конфигов");
                logDirect("§7> config verify <name> §8- §fПроверяет JSON-структуру без загрузки.");
                logDirect("§7> config dir §8- §fОткрывает папку с конфигами.");
                logDirectRaw(Text.literal(getLine()));
            }
        }
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 1) {
            return new TabCompleteHelper()
                    .append("load", "save", "list", "verify", "check", "dir")
                    .sortAlphabetically()
                    .filterPrefix(args[0])
                    .stream();
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase();
            if (action.equals("load") || action.equals("save") || action.equals("verify") || action.equals("check")) {
                return new TabCompleteHelper()
                        .append(getConfigs().toArray(new String[0]))
                        .filterPrefix(args[1])
                        .stream();
            }
        }
        return Stream.empty();
    }

    @Override
    public String getShortDesc() {
        return "Позволяет взаимодействовать с конфигами в чите";
    }

    @Override
    public List<String> getLongDesc() {
        return Arrays.asList(
                "С помощью этой команды можно загружать/сохранять конфиги",
                "Использование:",
                "> config load <name> - Загружает конфиг.",
                "> config save <name> - Сохраняет конфиг.",
                "> config list - Возвращает список конфигов",
                "> config verify <name> - Проверяет JSON и структуру без загрузки.",
                "> config dir - Открывает папку с конфигами."
        );
    }

    public List<String> getConfigs() {
        List<String> configs = new ArrayList<>();
        try {
            Path configDir = ConfigPath.getConfigDirectory();
            if (Files.exists(configDir)) {
                try (var files = Files.list(configDir)) {
                    files.filter(path -> path.toString().endsWith(".aegisconfig"))
                            .forEach(path -> {
                                String name = path.getFileName().toString();
                                configs.add(name.substring(0, name.length() - 12));
                            });
                }
            }
        } catch (IOException ignored) {}
        return configs.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private void verify(String[] args) {
        if (args.length != 2) {
            logDirect("Использование: config verify <name>", Formatting.RED);
            return;
        }
        try {
            Path file = ConfigPath.getConfigFile(args[1]);
            if (!Files.isRegularFile(file)) {
                logDirect("Конфигурация не найдена: " + args[1], Formatting.RED);
                return;
            }
            long size = Files.size(file);
            if (size > 16L * 1024 * 1024) {
                logDirect("Проверка остановлена: конфиг больше 16 МиБ.", Formatting.RED);
                return;
            }
            JsonElement parsed = JsonParser.parseString(Files.readString(file));
            if (!parsed.isJsonObject()) {
                logDirect("Ошибка структуры: корень должен быть JSON-объектом.", Formatting.RED);
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("modules") || !root.get("modules").isJsonObject()) {
                logDirect("Ошибка структуры: поле modules отсутствует или имеет неверный тип.", Formatting.RED);
                return;
            }
            int modules = 0;
            int malformed = 0;
            for (var entry : root.getAsJsonObject("modules").entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    malformed++;
                    continue;
                }
                modules++;
                JsonObject module = entry.getValue().getAsJsonObject();
                if (module.has("settings") && !module.get("settings").isJsonObject()) malformed++;
            }
            if (root.has("set") && !root.get("set").isJsonObject()) malformed++;
            if (root.has("experimentalGui") && !root.get("experimentalGui").isJsonObject()) malformed++;
            if (root.has("autobuy") && !root.get("autobuy").isJsonObject()) malformed++;
            logDirect(malformed == 0
                    ? "Конфиг структурно корректен · модулей " + modules + " · " + size + " байт · загрузка не выполнялась."
                    : "JSON читается, но найдено проблем структуры " + malformed + " · модулей " + modules
                    + " · загрузка не выполнялась.", malformed == 0 ? Formatting.GREEN : Formatting.YELLOW);
        } catch (IllegalArgumentException ex) {
            logDirect(ex.getMessage(), Formatting.RED);
        } catch (JsonParseException ex) {
            logDirect("Некорректный JSON · " + ex.getMessage(), Formatting.RED);
        } catch (IOException ex) {
            logDirect("Не удалось прочитать конфиг: " + ex.getMessage(), Formatting.RED);
        } catch (RuntimeException ex) {
            logDirect("Не удалось проверить конфиг: " + ex.getMessage(), Formatting.RED);
        }
    }
}
