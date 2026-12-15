package rich.command.impl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.floatprovider.ConstantFloatProvider;
import rich.util.sounds.MusicSession;
import rich.util.sounds.TrackInfo;
import rich.command.Command;
import rich.command.CommandManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

public final class VibeCommand extends Command {
    private static TrackSound playing;
    private static MusicSession current;
    private static final ThreadLocal<MusicSession> starting = new ThreadLocal<>();
    private static VibeCommand instance;
    private static String key;

    public static MusicSession session() {
        return current != null && !current.closed ? current : MusicSession.ambient();
    }

    public static MusicSession starting(Identifier id) {
        var song = starting.get();
        return song != null && song.resource.equals(id) ? song : null;
    }

    public static void togglePause() {
        if (current != null) current.paused = !current.paused;
    }

    public static void skip(int direction) {
        if (instance == null || current == null) return;
        var client = MinecraftClient.getInstance();
        boolean local = current.resource.getNamespace().equals("aegisvibe");
        var names = new ArrayList<>(local ? localTracks(client).keySet() : tracks(client).keySet());
        if (names.isEmpty()) return;
        String next = names.get(Math.floorMod(names.indexOf(key) + direction, names.size()));
        instance.execute("vibe", new String[]{(local ? "local:" : "minecraft:") + next});
    }

    public VibeCommand() {
        super("vibe", "Включает выбранный трек Minecraft. Без аргументов показывает список.");
        instance = this;
    }

    @Override
    public void execute(String label, String[] args) {
        MinecraftClient client = MinecraftClient.getInstance();
        String name = normalize(String.join(" ", args));
        if (name.equals("dir") || name.equals("directory")) {
            try {
                Files.createDirectories(directory(client));
                net.minecraft.util.Util.getOperatingSystem().open(directory(client));
                logDirect("Папка музыки: " + directory(client));
            } catch (IOException e) {
                logDirect("Не удалось открыть папку: " + e.getMessage(), Formatting.RED);
            }
            return;
        }
        if (List.of("pause", "resume", "next", "prev").contains(name)) {
            if (current == null) logDirect("Сначала включи трек через vibe.");
            else if (name.equals("next") || name.equals("prev")) skip(name.equals("next") ? 1 : -1);
            else current.paused = name.equals("pause");
            return;
        }
        if (name.equals("stop")) {
            stop(client);
            logDirect("Ручное воспроизведение остановлено.");
            return;
        }

        Map<String, Identifier> tracks = tracks(client);
        Map<String, Path> local = localTracks(client);
        if (tracks.isEmpty() && local.isEmpty()) {
            logDirect("Музыкальные ресурсы Minecraft пока недоступны.", Formatting.RED);
            return;
        }
        if (name.isEmpty() || name.equals("list")) {
            String command = CommandManager.getInstance().getPrefix() + label;
            logDirect("Треки Minecraft (" + tracks.size() + ") · " + command + " aria_math · " + command + " stop");
            List<String> names = new ArrayList<>(tracks.keySet());
            local.keySet().forEach(n -> names.add("local:" + n));
            for (int i = 0; i < names.size(); i += 4) {
                logDirect(String.join("  ·  ", names.subList(i, Math.min(i + 4, names.size()))));
            }
            return;
        }

        String localName = name.startsWith("local:") ? name.substring(6) : name;
        Path localFile = local.get(localName);
        if (localFile != null) {
            Identifier id = Identifier.of("aegisvibe", "local/" + Integer.toUnsignedString(localFile.toString().hashCode(), 16));
            LOCAL_FILES.put(id, localFile);
            play(client, id, localName);
            return;
        }
        if (name.startsWith("minecraft:")) name = name.substring(10);
        Identifier file = tracks.get(name);
        if (file == null) {
            logDirect("Трек не найден. Список: " + CommandManager.getInstance().getPrefix() + label + " list",
                    Formatting.RED);
            return;
        }

        play(client, file, name);
    }

    private void play(MinecraftClient client, Identifier file, String name) {
        TrackSound next = new TrackSound(file);
        MusicSession session = new MusicSession(next.soundLocation(), name, true);
        starting.set(session);
        SoundSystem.PlayResult result;
        try { result = client.getSoundManager().play(next); }
        finally { starting.remove(); }
        if (result == SoundSystem.PlayResult.NOT_STARTED) {
            logDirect("Не удалось запустить «" + name + "». Проверь громкость музыки и аудиоустройство.",
                    Formatting.RED);
            return;
        }
        stop(client);
        client.getMusicTracker().stop();
        playing = next;
        current = session;
        key = name;
        TrackInfo.load(session, LOCAL_FILES.get(file));
        logDirect("Сейчас играет " + name.replace('_', ' '), Formatting.GREEN);
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        if (args.length != 1) return Stream.empty();
        String partial = normalize(args[0]);
        return Stream.concat(Stream.of("list", "stop", "dir", "directory", "pause", "resume", "prev", "next"), Stream.concat(tracks(MinecraftClient.getInstance()).keySet().stream(), localTracks(MinecraftClient.getInstance()).keySet().stream()))
                .filter(name -> name.startsWith(partial));
    }

    public static boolean suppressBackgroundMusic(MinecraftClient client) {
        if (playing == null) return false;
        if (client.world != null && client.getSoundManager().isPlaying(playing)) return true;
        stop(client);
        return false;
    }

    private static void stop(MinecraftClient client) {
        if (playing != null) {
            client.getSoundManager().stop(playing);
            playing = null;
            current = null;
        }
    }

    private static final Map<Identifier, Path> LOCAL_FILES = new java.util.concurrent.ConcurrentHashMap<>();

    private static Path directory(MinecraftClient client) {
        return client.runDirectory.toPath().resolve("AegisNeo").resolve("music").toAbsolutePath();
    }

    public static Path localFile(Identifier id) {
        String path = id.getPath();
        if (!id.getNamespace().equals("aegisvibe") || !path.startsWith("sounds/") || !path.endsWith(".ogg")) return null;
        return LOCAL_FILES.get(Identifier.of("aegisvibe", path.substring(7, path.length() - 4)));
    }

    private static Map<String, Path> localTracks(MinecraftClient client) {
        Map<String, Path> result = new TreeMap<>();
        Path directory = directory(client);
        if (!Files.isDirectory(directory)) return result;
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(Files::isRegularFile).sorted().forEach(file -> {
                String filename = file.getFileName().toString();
                int dot = filename.lastIndexOf('.');
                if (dot > 0 && List.of("ogg", "mp3", "flac", "wav").contains(filename.substring(dot + 1).toLowerCase(Locale.ROOT))) {
                    result.putIfAbsent(normalize(filename.substring(0, dot)), file);
                }
            });
        } catch (IOException ignored) {
        }
        return result;
    }

    private static String normalize(String name) {
        return name.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
    }

    private static Map<String, Identifier> tracks(MinecraftClient client) {
        Map<String, Identifier> tracks = new TreeMap<>();
        for (String folder : List.of("sounds/music", "sounds/records")) {
            client.getResourceManager().findResources(folder, id ->
                    id.getNamespace().equals("minecraft") && id.getPath().endsWith(".ogg"))
                    .keySet().stream().sorted().forEach(file -> {
                        String path = file.getPath();
                        String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
                        tracks.putIfAbsent(name, Identifier.ofVanilla(path.substring("sounds/".length(), path.length() - 4)));
                    });
        }
        return tracks;
    }

    private static final class TrackSound extends AbstractSoundInstance {
        private final WeightedSoundSet soundSet;

        private TrackSound(Identifier file) {
            super(file, SoundCategory.MUSIC, SoundInstance.createRandom());
            relative = true;
            attenuationType = AttenuationType.NONE;
            sound = new Sound(file, ConstantFloatProvider.create(1), ConstantFloatProvider.create(1),
                    1, Sound.RegistrationType.FILE, true, false, 16);
            soundSet = new WeightedSoundSet(file, null);
            soundSet.add(sound);
        }

        Identifier soundLocation() { return sound.getLocation(); }

        @Override
        public WeightedSoundSet getSoundSet(SoundManager manager) {
            return soundSet;
        }
    }
}
