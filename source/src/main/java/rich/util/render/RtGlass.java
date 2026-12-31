package rich.util.render;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import org.slf4j.LoggerFactory;

/** The baked profile remains available while the per-frame DXR worker is
 * starting, resizing, throttled or unavailable. Both use the same adapter. */
public final class RtGlass {
    private RtGlass() {}
    public static final int BYTES = 128 * 4 * Float.BYTES;
    private static volatile Profile current;
    private static CompletableFuture<Void> task;
    private static boolean loaded;
    private static native String bake(float[] data);
    // Single-owner JNI context. Never touch the render thread's OpenGL context here.
    static native long openLive(String adapter);
    static native double traceLive(long handle, ByteBuffer panels, int count,
                                   ByteBuffer result, int pixels, int bounces, float time);
    static native void closeLive(long handle);

    public static final class Profile {
        public final String adapter;
        private final float[] values;
        private Profile(String name, float[] values) {
            adapter = name;
            this.values = values;
        }
        public void write(ByteBuffer buffer) {
            buffer.asFloatBuffer().put(values);
            buffer.position(buffer.position() + BYTES);
        }
    }

    public static boolean supportedPlatform() {
        return System.getProperty("os.name", "").startsWith("Windows")
                && "amd64".equalsIgnoreCase(System.getProperty("os.arch"));
    }

    public static Profile profile() { return current; }
    public static boolean available() {
        probe(false);
        return current != null;
    }
    public static synchronized boolean busy() { return task != null && !task.isDone(); }
    public static synchronized CompletableFuture<Void> probe(boolean refresh) {
        if (!supportedPlatform()) return CompletableFuture.completedFuture(null);
        if (task != null && (!refresh || !task.isDone())) return task;
        task = CompletableFuture.runAsync(() -> {
            try {
                if (!loaded) {
                    try (var in = RtGlass.class.getResourceAsStream("/natives/aegis-glass.dll")) {
                        if (in == null) return;
                        var file = Files.createTempFile("aegis-glass-", ".dll");
                        file.toFile().deleteOnExit();
                        Files.copy(in, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        System.load(file.toAbsolutePath().toString());
                        loaded = true;
                    }
                }
                float[] table = new float[BYTES / 4];
                String gpu = bake(table);
                if (gpu == null || !valid(table)) {
                    current = null;
                    return;
                }
                current = new Profile(gpu, table);
                LoggerFactory.getLogger(RtGlass.class).info("DXR 1.1 glass profile ready on {}", gpu);
            } catch (Exception | LinkageError failure) {
                current = null;
                LoggerFactory.getLogger(RtGlass.class).warn("DXR glass unavailable", failure);
            }
        });
        return task;
    }

    static boolean valid(float[] table) {
        if (table.length != BYTES / 4) return false;
        for (int i=0; i<table.length; i+=4) {
            if (!(table[i]>=0 && table[i]<2 && table[i+1]>0 && table[i+1]<4
                    && table[i+2]>=0 && table[i+2]<=1 && Float.isFinite(table[i+3]))) return false;
        }
        return table[510] > table[2] && table[508] > table[0];
    }
}
