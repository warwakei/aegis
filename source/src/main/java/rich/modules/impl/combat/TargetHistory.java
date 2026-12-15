package rich.modules.impl.combat;

import net.minecraft.util.math.Vec3d;

/** Motion samples are displacements per game tick, independent of render FPS. */
final class TargetHistory {
    private static final int WINDOW = 8;
    private final Vec3d[] samples = new Vec3d[WINDOW];
    private int tick = Integer.MIN_VALUE, count, head;
    private Vec3d previous;
    private Vec3d velocity = Vec3d.ZERO;
    private Vec3d acceleration = Vec3d.ZERO;
    private boolean gliding;
    private double coherence, braking;

    void sample(int now, Vec3d position, Vec3d step, boolean flying) {
        if (now == tick) return;
        boolean reset = previous == null || now != tick + 1 || flying != gliding
                || previous.squaredDistanceTo(position) > 36;
        Vec3d raw = reset ? (step.lengthSquared() <= 16 ? step : Vec3d.ZERO) : position.subtract(previous);
        double speed = raw.horizontalLength(), last = velocity.horizontalLength();
        double alignment = (raw.x * velocity.x + raw.z * velocity.z) / Math.max(1e-8, speed * last);
        boolean stopped = speed < 0.003;
        boolean turn = last > 0.02 && alignment < 0.25;
        if (reset || stopped || turn || speed < last * 0.38) count = 0;
        braking = reset || last < 0.02 ? 0 : Math.clamp(1 - speed / last, 0, 1);
        samples[head] = raw;
        head = (head + 1) % WINDOW;
        count = Math.min(count + 1, WINDOW);

        double x = 0, z = 0, weight = 1, sum = 0, travel = 0, dx = 0, dz = 0;
        for (int i = 0; i < count; i++) {
            Vec3d v = samples[(head + WINDOW - 1 - i) % WINDOW];
            x += weight * v.x;
            z += weight * v.z;
            sum += weight;
            weight *= flying ? 0.60 : 0.46;
            travel += v.horizontalLength();
            dx += v.x;
            dz += v.z;
        }
        // A short, straight history carries less evidence than sustained motion.
        coherence = Math.hypot(dx, dz) / Math.max(1e-8, travel) * Math.min(1, (count - 1) / 5.0);
        Vec3d filtered = new Vec3d(x / sum, raw.y, z / sum);
        double trustLatest = Math.clamp(0.28 + braking + (1 - alignment) * 0.5, 0, 1);
        Vec3d next = stopped ? new Vec3d(0, raw.y, 0) : filtered.lerp(raw, trustLatest);
        Vec3d change = next.subtract(velocity);
        acceleration = count <= 1 || change.lengthSquared() > 0.25
                ? Vec3d.ZERO : acceleration.lerp(change, 0.5);
        velocity = next;
        tick = now;
        previous = position;
        gliding = flying;
    }

    /** Confidence in continuation vs braking, stopping or reversing, not a hit probability. */
    double lead(int horizon, double referenceSpeed, boolean sneaking, boolean sprinting) {
        double pace = Math.clamp(velocity.horizontalLength() / Math.max(0.05, referenceSpeed), 0, 1);
        double persistence = coherence * coherence * (1 - braking);
        double speedWeight = (gliding ? 0.78 : sprinting ? 0.65 : 0.54) + 0.35 * pace;
        double uncertainty = Math.max(0, horizon - 3) * (1 - persistence * 0.9);
        double trust = persistence * speedWeight / (1 + uncertainty * 0.075);
        if (sneaking && !gliding) trust *= 0.46;
        return Math.clamp(0.39 + 0.33 * trust, 0.39, 0.72);
    }

    Vec3d velocity() { return velocity; }
    Vec3d acceleration() { return acceleration; }
}
