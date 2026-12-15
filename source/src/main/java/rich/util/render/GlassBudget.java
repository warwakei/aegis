package rich.util.render;

import java.util.Arrays;

/**
 * Render-thread controller. Measure the old glass in situ; don't assume a fixed
 * resolution, refresh rate, card speed, or that DXR and the game fully overlap.
 * A frame-time estimate is a target, not a guarantee against game/driver stalls.
 */
final class GlassBudget {
    private static final int MAX = GlassTiles.CAP, PROBE = 32768, FLOOR = 4096;
    private static final int LOSS = 120;
    private final double[] reference = new double[9];
    private final double[] costs = new double[3];
    private int warm, cursor, samples, idle, slow, fast, stable;
    private int cap = PROBE, requested, reflections = 2, previousArea;
    private double baseline, activeMs, restMs, recoveryMs, msPerPixel;

    int pixels() { return requested; }
    int bounces() { return reflections; }
    double baselineMs() { return baseline; }

    /** Sum dispatch and transfer costs conservatively. Only completed jobs count.
     * Normalize to the two-bounce path (entry, exit and two secondary hits). */
    void sample(int pixels, double workerMs, double uploadMs) {
        if (requested == 0 || pixels <= 0 || pixels > MAX || workerMs <= 0 || uploadMs < 0
                || !Double.isFinite(workerMs + uploadMs)) return;
        // Very small widgets mostly measure fixed dispatch overhead.
        costs[cursor] = (workerMs + uploadMs) / Math.max(FLOOR,pixels) * 4.0 / (2 + reflections);
        cursor = (cursor+1) % costs.length;
        if (samples < costs.length) samples++;
        if (samples < costs.length) return;
        // A single late callback or driver stall shouldn't collapse the resolution.
        double middle = Math.max(Math.min(costs[0],costs[1]),
                Math.min(Math.max(costs[0],costs[1]),costs[2]));
        if (msPerPixel == 0) msPerPixel = middle;
        else msPerPixel += (middle-msPerPixel) * (middle > msPerPixel ? .55 : .09);
    }

    /** Extra ms corresponding to 120 FPS, with a tighter cap on slower systems. */
    private double margin() {
        double fps = 1000 / baseline;
        double drop = fps > LOSS ? 1000 / (fps-LOSS) - baseline : Double.POSITIVE_INFINITY;
        return Math.min(drop, Math.min(3,baseline*.8));
    }

    private void calibrate() {
        requested = warm = slow = fast = stable = samples = 0;
        activeMs = 0;
    }

    private void pause() {
        calibrate();
        restMs = 1500;
        cap = FLOOR;
        reflections = 2;
        msPerPixel = 0;
    }

    void frame(double frameMs, int desiredPixels) {
        if (desiredPixels <= 0) {
            requested = 0;
            if (++idle == 24) {
                calibrate();
                cap = PROBE;
                reflections = 2;
                msPerPixel = 0;
            }
            return;
        }
        idle = 0;
        // Opening the seven-column GUI changes both the LUT-only frame time
        // and the number of rays by an order of magnitude.
        if (previousArea>0 && (desiredPixels>previousArea*3L || previousArea>desiredPixels*3L)) {
            calibrate();
            cap = PROBE;
            reflections = 2;
            msPerPixel = 0;
        }
        previousArea = desiredPixels;
        if (!(frameMs > 0) || !Double.isFinite(frameMs)) return;
        double elapsed = Math.min(100,frameMs);
        int desired = Math.min(MAX,desiredPixels);
        if (restMs > 0) {
            restMs -= elapsed;
            return;
        }
        if (activeMs >= 20000) calibrate();
        if (warm < reference.length + 2) {
            // Let outstanding work drain before measuring the LUT-only median.
            if (warm >= 2) reference[warm-2] = elapsed;
            if (++warm < reference.length + 2) return;
            Arrays.sort(reference);
            baseline = reference[reference.length/2];
        } else {
            // Don't chase the lowest outlier. Recheck the LUT if the entire scene
            // gets faster: dropping 120 FPS now costs fewer milliseconds.
            fast = elapsed < baseline*.93 ? fast+1 : 0;
            if (fast >= 5) {
                cap = Math.min(cap,PROBE);
                reflections = 2;
                calibrate();
                return;
            }
            if (elapsed > baseline + margin()*.82) slow++;
            else slow = Math.max(0,slow-1);
            if (slow >= 3) {
                if (requested <= FLOOR && reflections == 2) pause();
                else {
                    cap = Math.max(FLOOR,requested/2);
                    reflections = 2;
                    recoveryMs = 900;
                    calibrate(); // separate a slow scene from expensive glass
                }
                return;
            }
        }
        activeMs += elapsed;
        recoveryMs = Math.max(0,recoveryMs-elapsed);

        if (samples == costs.length) {
            // Keep 40% in reserve for the rest of the rendering pipeline.
            double available = margin()*.60 / msPerPixel;
            if (available < FLOOR*.85) {
                pause();
                return;
            }
            // Drop secondary rays first. Demand 15% spare capacity to add them back.
            while (reflections > 2 && desired*(2+reflections) > available*4) reflections--;
            int limit = Math.clamp((long)(available*4/(2+reflections)),FLOOR,MAX);
            if (cap > limit*1.10) {
                cap = limit;
                stable = 0;
            } else if (recoveryMs == 0 && ++stable >= 16) {
                stable = 0;
                if (cap < limit) cap = Math.min(limit,cap+cap/3);
                if (cap >= desired && reflections < 4 && desired*(3+reflections)*1.15 < available*4)
                    reflections++;
            }
        }
        requested = Math.min(cap,desired);
    }
}
