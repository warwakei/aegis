package rich.util.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.locks.LockSupport;
import org.slf4j.LoggerFactory;

/** Two bounded slots: the renderer can post the next batch even if the previous
 * one completed during GL rendering. No unbounded queue and no render-thread
 * waits. Each state change publishes the descriptor, map and result together. */
final class GlassWorker implements AutoCloseable, Runnable {
    private enum State { FREE, POSTED, READY }
    private static final class Slot {
        final GlassTiles.Tile[] map = new GlassTiles.Tile[GlassTiles.MAX];
        final ByteBuffer input = ByteBuffer.allocateDirect(GlassTiles.MAX*GlassTiles.DESCRIPTOR)
                .order(ByteOrder.nativeOrder());
        final ByteBuffer output = ByteBuffer.allocateDirect(GlassTiles.CAP*8).order(ByteOrder.nativeOrder());
        final GlassTiles geometry=new GlassTiles();
        int count, pixels, bounces, budget;
        long frame;
        double gpuMs, workerMs;
        float time;
        volatile State state = State.FREE;
    }

    private volatile boolean closed, failed, started;
    private final Thread thread;
    final String adapter;
    private Slot[] slots;
    private int read,write;
    private Slot current;
    // Render-thread snapshot, valid from ready() until release().
    GlassTiles.Tile[] tiles;
    int count, pixels, bounces;
    long frame;
    double gpuMs, workerMs;

    GlassWorker(String adapter) {
        this.adapter = adapter;
        thread = Thread.ofPlatform().daemon().name("Aegis-DXR").unstarted(this);
        thread.start();
    }

    // Wall time also includes waiting behind the game's GL queue. Charge GPU
    // time and up to 1.5 ns per readback pixel plus submission overhead.
    double costMs() {
        return gpuMs + Math.clamp(workerMs-gpuMs,0,.04+pixels*0.0000015);
    }

    boolean failed() { return failed; }
    boolean starting() { return !started && !failed; }

    boolean ready() {
        if (current!=null) return true;
        if (!started || slots[read].state!=State.READY) return false;
        if (slots[1-read].state==State.READY) {
            slots[read].state=State.FREE;
            read=1-read;
        }
        current=slots[read];
        tiles=current.map;
        pixels=current.pixels;
        count=current.count;
        bounces=current.bounces;
        frame=current.frame;
        gpuMs=current.gpuMs;
        workerMs=current.workerMs;
        return true;
    }

    void release() {
        current.state=State.FREE;
        current=null;
        read=1-read;
    }

    ByteBuffer data() {
        int padded = (pixels + GlassTiles.STRIDE-1) & -GlassTiles.STRIDE;
        return current.output.clear().limit(padded*8);
    }

    boolean submit(GlassTiles geometry, int budget, int reflections, long sequence, float seconds) {
        if (closed || failed || !started || slots[write].state != State.FREE) return false;
        Slot job=slots[write];
        if (budget<=0 || geometry.count==0) return false;
        job.geometry.snapshot(geometry);
        job.budget=budget;
        job.count = geometry.count;
        job.bounces = reflections;
        job.time = seconds;
        job.frame = sequence;
        job.state = State.POSTED;
        write=1-write;
        LockSupport.unpark(thread);
        return true;
    }

    @Override public void run() {
        long handle = 0;
        try {
            slots = new Slot[]{new Slot(),new Slot()};
            handle = RtGlass.openLive(adapter);
            if (handle == 0) throw new IllegalStateException("Could not open DXR device");
            started=true;
            int consume=0;
            while (!closed) {
                Slot job=slots[consume];
                if (job.state != State.POSTED) {
                    LockSupport.park();
                    continue;
                }
                long then=System.nanoTime();
                job.pixels=job.geometry.pack(job.map,job.input,job.budget);
                job.gpuMs = job.pixels==0 ? 0 : RtGlass.traceLive(handle,job.input,job.input.remaining()/GlassTiles.DESCRIPTOR,
                        job.output.clear(),job.pixels,job.bounces,job.time);
                job.workerMs = (System.nanoTime()-then)*1e-6;
                if (job.gpuMs < 0 || !Double.isFinite(job.gpuMs)) throw new IllegalStateException("DXR frame failed");
                job.state = State.READY;
                consume=1-consume;
            }
        } catch (RuntimeException | LinkageError error) {
            failed=true;
            LoggerFactory.getLogger(GlassWorker.class).warn("Live glass failed, keeping optical profile",error);
        } finally {
            if (handle != 0) RtGlass.closeLive(handle);
        }
    }

    @Override public void close() {
        closed = true;
        LockSupport.unpark(thread);
    }
}
