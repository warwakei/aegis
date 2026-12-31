package rich.command.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import rich.command.Command;
import rich.command.CommandManager;
import rich.command.helpers.Paginator;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public class HelpCommand extends Command {

    public HelpCommand() {
        super("help", "Список команд, поиск и справка", "h", "?");
    }

    @Override
    public void execute(String label, String[] args) {
        CommandManager manager = CommandManager.getInstance();
        String prefix = manager.getPrefix();
        String help = prefix + label;
        int end = args.length;
        int page = 1;
        if (end > 0 && args[end - 1].matches("[+-]?[0-9]+")) {
            try {
                page = Integer.parseInt(args[--end]);
            } catch (NumberFormatException e) {
                logDirect("Слишком большой номер страницы.", Formatting.RED);
                return;
            }
        }

        String query = String.join(" ", Arrays.copyOf(args, end));
        if (end == 1 && end == args.length) {
            Command exact = manager.getCommand(query);
            if (exact == null && query.startsWith(prefix)) {
                exact = manager.getCommand(query.substring(prefix.length()));
            }
            if (exact != null && !exact.hiddenFromHelp()) {
                showDetails(exact, prefix);
                return;
            }
        }

        String term = query.toLowerCase(Locale.ROOT);
        List<Command> commands = manager.getCommands().stream()
                .filter(cmd -> !cmd.hiddenFromHelp())
                .filter(cmd -> cmd.getAllNames().stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).contains(term))
                        || cmd.getShortDesc().toLowerCase(Locale.ROOT).contains(term))
                .sorted(Comparator.comparing(Command::getName))
                .toList();
        if (commands.isEmpty()) {
            logDirect("Ничего не найдено. Попробуйте часть названия или " + help + " для списка.", Formatting.RED);
            return;
        }

        Paginator<Command> paginator = new Paginator<>(commands);
        if (page < 1 || page > paginator.getTotalPages()) {
            logDirect("Допустимые страницы от 1 до " + paginator.getTotalPages() + ".", Formatting.RED);
            return;
        }
        paginator.setPage(page);
        paginator.display(() -> {
            logDirectRaw(Text.literal(getLine()));
            logDirect("§f§l" + (query.isEmpty() ? "ДОСТУПНЫЕ КОМАНДЫ" : "ПОИСК §r§f" + query)
                    + " §7(" + commands.size() + ")");
            logDirect("§7" + help + " <команда | поиск | страница> · Tab для подсказок");
            logDirectRaw(Text.literal(getLine()));
        }, command -> {
            String name = command.getName();
            MutableText row = Text.literal("§f" + prefix + name + " §8- §7" + command.getShortDesc());
            Text hint = Text.literal(String.join(", ", command.getAllNames()) + "\n§7Открыть справку");
            return row.setStyle(row.getStyle()
                    .withHoverEvent(new HoverEvent.ShowText(hint))
                    .withClickEvent(new ClickEvent.RunCommand(help + " " + name)));
        }, query.isEmpty() ? help : help + " " + query);
    }

    private void showDetails(Command command, String prefix) {
        logDirectRaw(Text.literal(getLine()));
        logDirect("§f§l" + prefix + command.getName());
        if (!command.getAliases().isEmpty()) {
            logDirect("§7Алиасы §f" + prefix + String.join(", " + prefix, command.getAliases()));
        }
        for (String line : command.getLongDesc()) {
            if (!line.isBlank()) logDirect("§7" + line);
        }
        logDirectRaw(Text.literal(getLine()));
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length > 1) return Stream.empty();
        String partial = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        return CommandManager.getInstance().getCommands().stream()
                .filter(cmd -> !cmd.hiddenFromHelp())
                .flatMap(cmd -> cmd.getAllNames().stream())
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(partial))
                .distinct().sorted();
    }

    @Override
    public List<String> getLongDesc() {
        String help = CommandManager.getInstance().getPrefix() + getName();
        return List.of(getShortDesc(),
                "> " + help + " [страница] — список команд",
                "> " + help + " <команда или алиас> — подробная справка",
                "> " + help + " <текст> [страница] — поиск по названиям, алиасам и описаниям",
                "Например, " + help + " cfg или " + help + " конфиг");
    }

    public static String getLine() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.textRenderer == null) {
            return "§8§m                    ";
        }

        int chatWidth = mc.options.getChatWidth().getValue().intValue();
        int scaledWidth = (int) (chatWidth * 280 + 40);

        int dashWidth = mc.textRenderer.getWidth("-");
        if (dashWidth <= 0) {
            dashWidth = 4;
        }

        int dashCount = (scaledWidth / dashWidth) - 2;
        dashCount = Math.max(10, Math.min(dashCount, 80));

        StringBuilder sb = new StringBuilder("§8§m");
        for (int i = 0; i < dashCount; i++) {
            sb.append("-");
        }

        return sb.toString();
    }
}