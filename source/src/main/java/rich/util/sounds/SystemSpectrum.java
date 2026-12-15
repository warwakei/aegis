package rich.util.sounds;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/**
 * Spectrum of the Windows default playback mix. A single worker owns WASAPI and
 * the FFTs. PCM never leaves that worker. Only the frequency bands are shared.
 */
public final class SystemSpectrum {
    private static final long IDLE = 750_000_000L;
    private static final long STALE = 125_000_000L;
    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows")
            && System.getProperty("os.arch", "").equalsIgnoreCase("amd64");
    private static volatile long requested;
    private static volatile int generation;
    private static volatile Snapshot latest;
    private static volatile boolean parked;
    private record Snapshot(float[] values, long timestamp, int generation) {}

    private static final class Reader {
        static final Thread THREAD = Thread.ofPlatform().daemon().name("Aegis-WASAPI")
                .start(SystemSpectrum::monitor);
    }

    /** Read-only shared bands; null during silence, startup or device changes. */
    public static float[] current() {
        if (!WINDOWS) return null;
        long now = requested = System.nanoTime();
        Thread thread = Reader.THREAD;
        if (parked) LockSupport.unpark(thread);
        Snapshot frame = latest;
        return frame != null && frame.generation == generation && now - frame.timestamp < STALE
                ? frame.values : null;
    }

    /** Forget the old mix immediately. The next native poll releases the device. */
    public static void stop() {
        if (requested == 0) return;
        requested = 0;
        generation++;
        latest = null;
    }

    private static boolean active() {
        long last = requested;
        return last != 0 && System.nanoTime() - last < IDLE;
    }

    private static void monitor() {
        try {
            try (var src = SystemSpectrum.class.getResourceAsStream("/natives/aegis-loopback.dll")) {
                if (src == null) return;
                var dll = Files.createTempFile("aegis-loopback-", ".dll");
                dll.toFile().deleteOnExit();
                Files.copy(src, dll, StandardCopyOption.REPLACE_EXISTING);
                System.load(dll.toAbsolutePath().toString());
            }
            while (!Thread.currentThread().isInterrupted()) {
                parked = true;
                while (!active() && !Thread.currentThread().isInterrupted()) LockSupport.park();
                parked = false;
                if (Thread.currentThread().isInterrupted()) break;
                SystemSpectrum session = new SystemSpectrum();
                int result = session.capture(session.samples);
                latest = null;
                if (result < 0 && active()) TimeUnit.SECONDS.sleep(2);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError unavailable) {
            System.err.println("System spectrum unavailable: " + unavailable.getClass().getSimpleName());
        } finally {
            latest = null;
        }
    }

    private final int ticket = generation;
    private final FloatBuffer samples = ByteBuffer.allocateDirect(4096 * 2 * Float.BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private Stereo meter;
    private long lastPacket;

    private SystemSpectrum() {}
    private native int capture(FloatBuffer interleaved);

    /** JNI callback on the capture thread, including empty polls during silence. */
    private boolean update(int sampleRate, int frames) {
        if (!active() || generation != ticket || Thread.currentThread().isInterrupted()) return false;
        long now = System.nanoTime();
        if (lastPacket != 0 && now - lastPacket >= STALE) {
            meter = null;
            latest = null;
            lastPacket = 0;
        }
        if (frames > 0) {
            if (meter == null) meter = new Stereo(sampleRate);
            lastPacket = now;
            float[] levels = meter.analyze(samples, frames);
            latest = levels == null ? null : new Snapshot(levels, now, ticket);
        }
        return true;
    }

    // Merge after the FFT so out-of-phase stereo content cannot cancel out.
    static final class Stereo {
        private final SpectrumAnalyzer left, right;
        Stereo(int rate) {
            left = SpectrumAnalyzer.live(rate);
            right = SpectrumAnalyzer.live(rate);
        }

        float[] analyze(FloatBuffer stereo, int frames) {
            float[] bands = left.liveBands(stereo, frames, 0);
            float[] other = right.liveBands(stereo, frames, 1);
            boolean audible = false;
            for (int i = 0; i < bands.length; i++) {
                bands[i] = Math.max(bands[i], other[i]);
                audible |= bands[i] > 0;
            }
            return audible ? bands : null;
        }
    }
}
