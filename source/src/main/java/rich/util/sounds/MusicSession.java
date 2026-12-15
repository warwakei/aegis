package rich.util.sounds;

import net.minecraft.util.Identifier;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Song identity is per play, even when the same file is restarted. */
public final class MusicSession {
    private static final ExecutorService FFT = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Aegis-spectrum").factory());
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static volatile MusicSession ambient;
    public final Identifier resource;
    public final boolean manual;
    public volatile String title, artist;
    public volatile double duration;
    public volatile boolean paused, closed;
    public volatile TrackInfo.Cover cover;
    private volatile SpectrumAnalyzer analyzer;
    private volatile float[] levels = new float[SpectrumAnalyzer.BANDS];
    private int rate;
    private volatile Cursor cursor = new Cursor(0, 0, false);
    private record Cursor(long frame, long at, boolean running) {}
    private long scheduled;

    public MusicSession(Identifier resource, String name, boolean manual) {
        this.resource = resource;
        this.manual = manual;
        this.title = name.replace('_', ' ');
        artist = resource.getNamespace().equals("aegisvibe") ? "Local" : "Minecraft";
    }

    public static MusicSession ambient() { return ambient; }

    SpectrumAnalyzer attach(int rate) {
        this.rate = rate;
        return analyzer = new SpectrumAnalyzer(rate);
    }

    void update(long frame, boolean running) {
        cursor = new Cursor(frame, System.nanoTime(), running);
        if (!manual && running) ambient = this;
    }

    void close() {
        closed = true;
        if (ambient == this) ambient = null;
        analyzer = null;
    }

    public boolean running() { return !paused && cursor.running && !closed; }

    private long position() {
        Cursor c = cursor;
        long drift = running() ? (long)(Math.clamp((System.nanoTime() - c.at) * 1e-9, 0, .1) * rate) : 0;
        SpectrumAnalyzer data = analyzer;
        return data == null ? c.frame : Math.min(data.frames(), c.frame + drift);
    }

    public double seconds() { return position() / (double)Math.max(1, rate); }

    /** Both the compact player and full HUD share one bounded analysis stream. */
    public float[] spectrum() {
        SpectrumAnalyzer data = analyzer;
        long now = System.nanoTime();
        if (data != null && running() && now - scheduled >= 12_000_000L && busy.compareAndSet(false, true)) {
            long frame = position();
            scheduled = now;
            FFT.execute(() -> {
                try { levels = data.bands(frame); }
                finally { busy.set(false); }
            });
        }
        return levels;
    }
}
