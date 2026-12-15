package rich.command.impl;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.util.Formatting;
import rich.command.Command;
import rich.util.PlayerPresence;

import java.awt.AWTException;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public final class NotifyCommand extends Command {
    private final Map<String, String> watched = new LinkedHashMap<>();
    private final Map<String, Integer> absentTicks = new HashMap<>();
    private final Path file;
    private ClientPlayNetworkHandler connection;
    private int warmup;
    private TrayIcon trayIcon;

    public NotifyCommand() {
        super("notify", "Уведомления о входе игрока. .notify <ник>, .notify remove <ник>, .notify list");
        file = MinecraftClient.getInstance().runDirectory.toPath().resolve("AegisNeo/configs/notify-players.txt");
        try {
            if (Files.exists(file)) Files.readAllLines(file).stream().filter(PlayerPresence::validName)
                    .forEach(name -> watched.put(PlayerPresence.key(name), name));
        } catch (IOException e) {
            System.err.println("[Aegis notify] " + e.getMessage());
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    @Override
    public void execute(String label, String[] args) {
        if (args.length == 0 || args.length == 1 && args[0].equalsIgnoreCase("list")) {
            logDirect(watched.isEmpty() ? "Список пуст. .notify <ник> — добавить."
                    : "Слежу за входом: " + String.join(", ", watched.values()));
            return;
        }

        boolean remove = args.length == 2 && args[0].equalsIgnoreCase("remove");
        if ((!remove && args.length != 1) || !PlayerPresence.validName(args[args.length - 1])) {
            logDirect("Использование: .notify <ник> или .notify remove <ник>", Formatting.RED);
            return;
        }
        String name = args[args.length - 1];
        String key = PlayerPresence.key(name);
        Map<String, String> updated = new LinkedHashMap<>(watched);
        if (remove) {
            if (updated.remove(key) == null) {
                logDirect("Этого игрока нет в списке.");
                return;
            }
        } else if (updated.putIfAbsent(key, name) != null) {
            logDirect("Этот игрок уже в списке.");
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "notify-", ".tmp");
            try {
                Files.write(temp, updated.values());
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            logDirect("Не удалось сохранить список: " + e.getMessage(), Formatting.RED);
            return;
        }
        watched.clear();
        watched.putAll(updated);
        var client = MinecraftClient.getInstance();
        if (remove) {
            absentTicks.remove(key);
        } else {
            var online = PlayerPresence.online(client);
            absentTicks.put(key, online.contains(key) || PlayerPresence.vanished(client, online).stream()
                    .anyMatch(entry -> PlayerPresence.key(entry.name()).equals(key)) ? 0 : 20);
        }
        logDirect(remove ? "Убрал из списка: " + name : "Сообщу о следующем входе: " + name, Formatting.GREEN);
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
            return watched.values().stream().filter(name -> PlayerPresence.key(name).startsWith(PlayerPresence.key(args[1])));
        }
        if (args.length != 1) return Stream.empty();
        return Stream.of("list", "remove").filter(name -> name.startsWith(PlayerPresence.key(args[0])));
    }

    private void tick(MinecraftClient client) {
        var next = client.getNetworkHandler();
        if (next != connection) {
            connection = next;
            absentTicks.clear();
            warmup = 20;
        }
        if (client.world == null || client.player == null || next == null || watched.isEmpty()) return;
        Set<String> online = PlayerPresence.online(client);
        Map<String, String> vanished = new HashMap<>();
        for (var entry : PlayerPresence.vanished(client, online)) {
            vanished.put(PlayerPresence.key(entry.name()), entry.name());
        }

        for (var watch : watched.entrySet()) {
            String key = watch.getKey();
            boolean present = online.contains(key) || vanished.containsKey(key);
            int absent = absentTicks.getOrDefault(key, 0);
            if (present) {
                if (warmup == 0 && absent >= 20) {
                    String message = watch.getValue() + " зашёл" + (vanished.containsKey(key) ? " (ваниш)" : "");
                    logDirect(message, Formatting.GREEN);
                    rich.screens.hud.DynamicIsland.alert(message, 3200);
                    desktop(client, message);
                }
                absentTicks.put(key, 0);
            } else {
                absentTicks.put(key, Math.min(20, absent + 1));
            }
        }
        if (warmup > 0) warmup--;
    }

    private void desktop(MinecraftClient client, String message) {
        EventQueue.invokeLater(() -> {
            try {
                if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
                    client.execute(() -> logDirect("Системные уведомления недоступны на этом клиенте.", Formatting.RED));
                    return;
                }
                if (trayIcon == null) {
                    BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                    var graphics = icon.createGraphics();
                    try {
                        graphics.setColor(new java.awt.Color(0x8263B4));
                        graphics.fillRoundRect(0, 0, 16, 16, 5, 5);
                        graphics.setColor(java.awt.Color.WHITE);
                        graphics.drawString("A", 4, 12);
                    } finally {
                        graphics.dispose();
                    }
                    TrayIcon candidate = new TrayIcon(icon, "Aegis Notify");
                    SystemTray.getSystemTray().add(candidate);
                    trayIcon = candidate;
                }
                trayIcon.displayMessage("Aegis Notify", message, TrayIcon.MessageType.INFO);
            } catch (AWTException | RuntimeException e) {
                client.execute(() -> logDirect("Windows не показала уведомление: " + e.getMessage(), Formatting.RED));
            }
        });
    }
}
