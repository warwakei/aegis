package rich.screens.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import rich.command.impl.VibeCommand;
import rich.modules.impl.render.Hud;
import rich.util.sounds.MusicSession;
import rich.util.sounds.SystemSpectrum;
import rich.util.sounds.WindowsMedia;

/** Render-thread arbiter shared by the two widgets. Never request a loopback
 * stream just to display a title. No system data enters the .vibe queue. */
final class LiveMusic {
    private static MusicSession windows;
    private static WindowsMedia.Track snapshot;
    private static boolean listen;
    private LiveMusic() {}

    static boolean includeGame(boolean local, double musicVolume) {
        return local || musicVolume > 0;
    }

    static boolean preferGame(boolean game, boolean paused) {
        return game && paused;
    }

    static MusicSession current(Hud hud) {
        if (hud == null) return null;
        var game = VibeCommand.session();
        var options = MinecraftClient.getInstance().options;
        if (game != null && (game.closed || !includeGame(game.manual && game.resource.getNamespace().equals("aegisvibe"),
                options.getSoundVolume(SoundCategory.MUSIC)))) game = null;
        boolean enabled = hud.systemMedia.isValue() && hud.systemSpectrum.isValue();
        if (listen && !enabled) SystemSpectrum.stop();
        listen = enabled;
        if (!hud.systemMedia.isValue() || game != null && game.manual) return game;
        var track = WindowsMedia.current();
        if (track == null || preferGame(game != null,track.paused())) return game;
        if (!track.sameSong(snapshot)) {
            windows = new MusicSession(Identifier.of("rich","windows_media"),track.title(),false);
            windows.title = track.title();
            windows.artist = track.artist().isBlank() ? "Windows" : track.artist();
        }
        windows.paused = track.paused();
        windows.duration = track.duration();
        snapshot = track;
        return windows;
    }

    // A player without a Windows media session has no known title or transport.
    // Keep that optional device meter out of the island and the music queue.
    static boolean showMix(Hud hud, MusicSession song) {
        return listen && hud != null && hud.mixFallback.isValue()
                && (song == null || external(song) && song.paused);
    }

    static boolean external(MusicSession song) { return song != null && song == windows; }

    static double seconds(MusicSession song, long now) {
        if (song == null) return 0;
        return external(song) ? snapshot.seconds(now) : song.seconds();
    }

    static float[] levels(MusicSession song) {
        if (song == null || song.closed || song.paused) return null;
        if (external(song)) return listen ? SystemSpectrum.current() : null;
        return song.running() ? song.spectrum() : null;
    }
}
