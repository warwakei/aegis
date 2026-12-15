package rich.util.render;

import org.lwjgl.opengl.GL;
import rich.modules.module.ModuleStructure;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL33.*;

/** Collect only while the widget is actually rendered. Never wait for the GPU. */
public final class FrameProfiler {
    private static volatile boolean active;
    private static volatile boolean cpuPage;
    private static boolean nextCpu;
    private static final java.lang.management.ThreadMXBean threads = ManagementFactory.getThreadMXBean();

    public static boolean cpuSupported() {
        return threads.isCurrentThreadCpuTimeSupported() && threads.isThreadCpuTimeEnabled();
    }
    private static boolean requested, measureGpu;
    private static long lastFrame, interval, gcStart;
    private static final long[] times = new long[180];
    private static int cursor, count;
    private static final Map<String, LongAdder> costs = new ConcurrentHashMap<>();
    private static final java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
    private static final List<java.lang.management.GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();

    public record Cost(String name, double ms) {}
    public record Sample(double median, double p99, double spike, double cpu, long heap, long gc,
                         List<Cost> handlers, float[] graph) {}
    private static Sample sample = new Sample(0,0,0,-1,0,0,List.of(),new float[48]);
    public static Sample sample(boolean gpu, boolean cpu) {
        nextCpu = cpu && cpuSupported();
        requested = true;
        measureGpu = gpu;
        return sample;
    }

    public static long start(Object owner) {
        if (!active || !(owner instanceof ModuleStructure)) return 0;
        // The negative encoding preserves a real zero CPU reading on a new thread.
        if (cpuPage) {
            long cost = threads.getCurrentThreadCpuTime();
            return cost < 0 ? 0 : -1 - cost;
        }
        return System.nanoTime();
    }

    public static void finish(Object owner, long start) {
        if (start == 0) return;
        if (!active || (start < 0) != cpuPage) return;
        long elapsed = start < 0 ? threads.getCurrentThreadCpuTime() + start + 1 : System.nanoTime() - start;
        if (elapsed < 0) return;
        costs.computeIfAbsent(((ModuleStructure)owner).getName(), key -> new LongAdder()).add(elapsed);
    }

    private static long gcMillis() {
        long ms = 0;
        for (var c : collectors) ms += Math.max(0, c.getCollectionTime());
        return ms;
    }

    public static void beginFrame() {
        poll();
        if (!requested) {
            if (active) {
                active = false;
                lastFrame = 0;
                cursor = count = 0;
                costs.clear();
                gpu = List.of();
                renderMillis = -1;
            }
            return;
        }
        if (cpuPage != nextCpu) {
            cpuPage = nextCpu;
            costs.clear();
            sample = new Sample(sample.median, sample.p99, sample.spike, sample.cpu, sample.heap,
                    sample.gc, List.of(), sample.graph);
            interval = System.nanoTime();
            gcStart = gcMillis();
        }
        active = true;
        requested = false;
        long now = System.nanoTime();
        if (lastFrame == 0) {
            interval = now;
            gcStart = gcMillis();
        } else {
            times[cursor] = now - lastFrame;
            cursor = (cursor + 1) % times.length;
            count = Math.min(times.length, count + 1);
            if (now - interval >= 750_000_000L) {
                double elapsed = (now - interval) / 1e9;
                long gc = gcMillis();
                long[] sorted = Arrays.copyOf(times, count);
                Arrays.sort(sorted);
                List<Cost> handlers = new ArrayList<>();
                costs.forEach((name, sum) -> {
                    long spent = sum.sumThenReset();
                    if (spent > 0) handlers.add(new Cost(name, spent / (1e6 * elapsed)));
                });
                handlers.sort(Comparator.comparingDouble(Cost::ms).reversed());
                float[] graph = new float[48];
                for (int j = 0; j < count; j++) {
                    int bin = (j * graph.length) / count;
                    long dt = times[Math.floorMod(cursor - count + j, times.length)];
                    graph[bin] = Math.max(graph[bin], (float)Math.min(1, dt / 33_333_333.0));
                }
                Runtime rt = Runtime.getRuntime();
                double cpu = os instanceof com.sun.management.OperatingSystemMXBean mx ? mx.getProcessCpuLoad() : -1;
                sample = new Sample(percentile(sorted, .5), percentile(sorted, .99), sorted[count-1] / 1e6,
                        cpu, (rt.totalMemory()-rt.freeMemory()) >> 20, gc - gcStart, handlers, graph);
                gcStart = gc;
                interval = now;
            }
        }
        lastFrame = now;
        if (measureGpu && !pending && now - lastQuery > 650_000_000L
                && gpuSupported()) {
            used = 0;
            taking = true;
            lastQuery = now;
            stamp();
        }
    }

    static double percentile(long[] sorted, double p) {
        if (sorted.length == 0) return 0;
        return sorted[Math.clamp((int)Math.ceil(sorted.length * p)-1, 0, sorted.length-1)] / 1e6;
    }

    // One bounded frame sample. GL_TIMESTAMP pairs coexist with Minecraft's elapsed-time queries.
    private static final int[] ids = new int[1026];
    private static final String[] groups = new String[512];
    private static boolean taking, pending, clipped;
    private static int used;
    private static long lastQuery;
    private static List<Cost> gpu = List.of();
    private static double renderMillis = -1;
    public static List<Cost> gpuCosts() { return gpu; }
    public static double gpuMillis() { return renderMillis; }
    public static boolean truncated() { return clipped; }

    private static void stamp() {
        if (ids[used] == 0) ids[used] = glGenQueries();
        glQueryCounter(ids[used++], GL_TIMESTAMP);
    }

    public static boolean startDraw(String group) {
        if (!taking || used >= ids.length - 2) return false;
        groups[used / 2] = group;
        stamp();
        return true;
    }

    public static void endDraw(boolean measured) {
        if (measured) stamp();
    }

    public static void endFrame() {
        if (!taking) return;
        taking = false;
        stamp();
        pending = true;
    }

    public static boolean gpuSupported() {
        return GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_timer_query;
    }

    private static void poll() {
        if (!pending || glGetQueryObjecti(ids[used-1], GL_QUERY_RESULT_AVAILABLE) == 0) return;
        pending = false;
        if (!active || !measureGpu) return;
        Map<String, Double> results = new HashMap<>();
        long start = glGetQueryObjectui64(ids[0], GL_QUERY_RESULT);
        long end = glGetQueryObjectui64(ids[used-1], GL_QUERY_RESULT);
        renderMillis = Math.max(0, end - start) / 1e6;
        for (int i = 1; i + 1 < used - 1; i += 2) {
            long a = glGetQueryObjectui64(ids[i], GL_QUERY_RESULT);
            long b = glGetQueryObjectui64(ids[i+1], GL_QUERY_RESULT);
            results.merge(groups[i/2], Math.max(0,b-a) / 1e6, Double::sum);
        }
        clipped = used == ids.length;
        gpu = results.entrySet().stream().map(e -> new Cost(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingDouble(Cost::ms).reversed()).toList();
    }

    public static void close() {
        for (int id : ids) if (id != 0) glDeleteQueries(id);
        Arrays.fill(ids,0);
        active = taking = pending = requested = false;
    }

    private FrameProfiler() {}
}
