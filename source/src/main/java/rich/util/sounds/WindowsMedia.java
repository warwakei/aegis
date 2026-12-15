package rich.util.sounds;

import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;

/** Read-only Windows system media controls. No audio capture or player commands. */
public final class WindowsMedia {
    private WindowsMedia() {}
    private static native String[] snapshot();
    private static volatile long requested;
    private static volatile Track latest;
    private static boolean started;

    public record Track(String source, String title, String artist, double position,
                        double duration, boolean paused, long sampled) {
        public boolean sameSong(Track other) {
            return other != null && title.equals(other.title) && artist.equals(other.artist)
                    && source.equals(other.source);
        }
        public double seconds(long now) {
            double elapsed = paused ? 0 : Math.clamp((now-sampled)*1e-9,0,2);
            return duration > 0 ? Math.min(duration,position+elapsed) : position+elapsed;
        }
    }

    static Track decode(String[] fields, long now) {
        if (fields == null || fields.length != 6 || fields[1].isBlank()) return null;
        return new Track(fields[0],fields[1].strip(),fields[2].strip(),
                Math.max(0,Long.parseLong(fields[3])*1e-7),
                Math.max(0,Long.parseLong(fields[4])*1e-7),fields[5].equals("1"),now);
    }

    // Render thread only. Stop polling when the widget is no longer being drawn.
    public static Track current() {
        long now = requested = System.nanoTime();
        if (!started) {
            started = true;
            if (System.getProperty("os.name","").startsWith("Windows")
                    && System.getProperty("os.arch","").equalsIgnoreCase("amd64"))
                Thread.ofPlatform().daemon().name("Aegis-WinRT").start(WindowsMedia::monitor);
        }
        Track track = latest;
        return track != null && now-track.sampled < 3_000_000_000L ? track : null;
    }

    private static void monitor() {
        try {
            try (var src = WindowsMedia.class.getResourceAsStream("/natives/aegis-media.dll")) {
                if (src == null) return;
                var dll = Files.createTempFile("aegis-media-", ".dll");
                dll.toFile().deleteOnExit();
                Files.copy(src,dll,StandardCopyOption.REPLACE_EXISTING);
                System.load(dll.toAbsolutePath().toString());
            }
            Track raw = null;
            while (!Thread.currentThread().isInterrupted()) {
                if (System.nanoTime()-requested < 2_000_000_000L) {
                    var fields = snapshot();
                    long now = System.nanoTime();
                    var next = decode(fields,now);
                    var prev = latest;
                    if (next != null && !next.paused && next.sameSong(raw) && !raw.paused
                            && next.position == raw.position && prev != null) {
                        latest = new Track(next.source,next.title,next.artist,prev.seconds(now),next.duration,false,now);
                    } else latest = next;
                    raw = next;
                } else {
                    latest = null;
                    raw = null;
                }
                TimeUnit.MILLISECONDS.sleep(750);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError unavailable) {
            System.err.println("System media unavailable: "+unavailable.getClass().getSimpleName());
        } finally {
            latest = null;
        }
    }
}
