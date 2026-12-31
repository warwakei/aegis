package rich.command;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import rich.command.impl.*;
import rich.events.api.EventManager;
import rich.events.api.EventHandler;
import rich.events.impl.ChatEvent;
import rich.events.impl.TabCompleteEvent;
import rich.util.config.impl.prefix.PrefixConfig;
import rich.util.string.chat.ChatMessage;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

public class CommandManager {
    private static CommandManager instance;
    private final List<Command> commands;
    private String prefix;

    public CommandManager() {
        instance = this;
        this.commands = new CopyOnWriteArrayList<>();
        this.prefix = PrefixConfig.getInstance().getPrefix();
    }

    public static CommandManager getInstance() {
        return instance;
    }

    public void init() {
        registerCommand(new HelpCommand());
        registerCommand(new DoctorCommand());
        registerCommand(new ModulesCommand());
        registerCommand(new InspectCommand());
        registerCommand(new ConfigCommand());
        registerCommand(new AutoBuyCommand());
        registerCommand(new FriendCommand());
        registerCommand(new IgnoreCommand());

        registerCommand(new MacroCommand());
        registerCommand(new BindCommand());
        registerCommand(new PrefixCommand());
        registerCommand(new WayCommand());
        registerCommand(new StaffCommand());
        registerCommand(new BlockESPCommand());
        registerCommand(new VibeCommand());
        registerCommand(new NotifyCommand());
        registerCommand(new SetCommand());
        registerCommand(new DebugSnapshotCommand());

        EventManager.register(this);
    }

    public void registerCommand(Command command) {
        commands.add(command);
    }

    public void unregisterCommand(Command command) {
        commands.remove(command);
    }

    public Command getCommand(String name) {
        return commands.stream()
                .filter(cmd -> cmd.matches(name))
                .findFirst()
                .orElse(null);
    }

    public List<Command> getCommands() {
        return new ArrayList<>(commands);
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    @EventHandler
    public void onChat(ChatEvent event) {
        String msg = event.getMessage();
        if (msg.startsWith(prefix)) {
            event.cancel();
            String commandStr = msg.substring(prefix.length());

            if (commandStr.trim().isEmpty()) {
                execute("help");
                return;
            }

            if (!execute(commandStr)) {
                String name = commandStr.strip().split("\\s+", 2)[0];
                String suggestion = closest(name, commands.stream().filter(c -> !c.hiddenFromHelp())
                        .flatMap(c -> c.getAllNames().stream()));
                sendError("Неизвестная команда " + name + ". " + (suggestion == null
                        ? "Список команд — " + prefix + "help" : "Возможно, " + prefix + suggestion + "?"));
            }
        }
    }

    @EventHandler
    public void onTabComplete(TabCompleteEvent event) {
        String eventPrefix = event.prefix;

        if (!eventPrefix.startsWith(prefix)) {
            return;
        }

        String msg = eventPrefix.substring(prefix.length());
        Stream<String> stream = tabComplete(msg);

        String[] parts = msg.split(" ", -1);
        if (parts.length <= 1) {
            stream = stream.map(x -> prefix + x);
        }

        event.completions = stream.toArray(String[]::new);
    }

    public boolean execute(String input) {
        if (input == null || input.trim().isEmpty()) {
            return execute("help");
        }

        String[] parts = input.trim().split("\\s+", 2);
        String commandName = parts[0];
        String[] args = parts.length > 1 ? parts[1].split("\\s+") : new String[0];

        Command command = getCommand(commandName);
        if (command != null) {
            try {
                if (args.length == 1 && List.of("/?", "--help", "-h").contains(args[0])) {
                    getCommand("help").execute("help", new String[]{command.getName()});
                } else if (command instanceof SetCommand set) set.raw(input.stripLeading().substring(commandName.length()));
                else command.execute(commandName, args);
                return true;
            } catch (Exception e) {
                sendError("Ошибка при выполнении команды: " + e.getMessage());
                e.printStackTrace();
                return true;
            }
        }

        return false;
    }

    // Suggestions are advisory. A typo must never run a different command.
    public static String closest(String input, Stream<String> candidates) {
        String s = input.toLowerCase(Locale.ROOT);
        if (s.length() < 2 || s.length() > 64) return null;
        int best = s.length() < 4 ? 1 : 2;
        String result = null;
        for (String candidate : candidates.sorted().toList()) {
            String t = candidate.toLowerCase(Locale.ROOT);
            if (Math.abs(t.length() - s.length()) > best) continue;
            int[] cost = new int[t.length() + 1];
            Arrays.setAll(cost, i -> i);
            for (int i = 1; i <= s.length(); i++) {
                int diagonal = cost[0];
                cost[0] = i;
                for (int j = 1; j <= t.length(); j++) {
                    int old = cost[j];
                    cost[j] = Math.min(Math.min(old, cost[j-1]) + 1,
                            diagonal + (s.charAt(i-1) == t.charAt(j-1) ? 0 : 1));
                    diagonal = old;
                }
            }
            if (cost[t.length()] <= best) {
                result = candidate;
                best = cost[t.length()] - 1;
            }
        }
        return result;
    }

    public Stream<String> tabComplete(String input) {
        if (input == null) {
            input = "";
        }

        String[] args = input.split("\\s+", -1);

        if (args.length <= 1) {
            String partial = args.length == 0 ? "" : args[0].toLowerCase();
            return getCommandSuggestions(partial);
        }

        String commandName = args[0];
        Command command = getCommand(commandName);

        if (command != null) {
            String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
            if (subArgs.length == 1 && (subArgs[0].startsWith("-") || subArgs[0].startsWith("/"))) {
                return Stream.concat(Stream.of("/?", "--help", "-h").filter(v -> v.startsWith(subArgs[0])),
                        command.tabComplete(commandName, subArgs)).distinct();
            }
            return command.tabComplete(commandName, subArgs);
        }

        return Stream.empty();
    }

    private Stream<String> getCommandSuggestions(String partial) {
        if (partial.isEmpty()) {
            return commands.stream()
                    .map(Command::getName)
                    .sorted();
        }

        Set<String> suggestions = new LinkedHashSet<>();

        for (Command cmd : commands) {
            String mainName = cmd.getName();

            if (mainName.toLowerCase().startsWith(partial)) {
                suggestions.add(mainName);
            } else {
                for (String alias : cmd.getAliases()) {
                    if (alias.toLowerCase().startsWith(partial)) {
                        suggestions.add(alias);
                        break;
                    }
                }
            }
        }

        return suggestions.stream().sorted();
    }

    public void sendMessage(String message) {
        ChatMessage.brandmessage(message);
    }

    public void sendSuccess(String message) {
        if (MinecraftClient.getInstance().player != null) {
            Text prefixText = ChatMessage.brandmessage();
            Text formattedMessage = prefixText.copy()
                    .append(Text.literal(" -> ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(message).formatted(Formatting.GREEN));
            MinecraftClient.getInstance().player.sendMessage(formattedMessage, false);
        }
    }

    public void sendError(String message) {
        if (MinecraftClient.getInstance().player != null) {
            Text prefixText = ChatMessage.brandmessage();
            Text formattedMessage = prefixText.copy()
                    .append(Text.literal(" -> ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(message).formatted(Formatting.RED));
            MinecraftClient.getInstance().player.sendMessage(formattedMessage, false);
        }
    }

    public void sendRaw(Text text) {
        if (MinecraftClient.getInstance().player != null) {
            MinecraftClient.getInstance().player.sendMessage(text, false);
        }
    }
}
