package rich.util.animations;

/** Time-based responses. Use the same timestamp for every child in a single frame. */
public final class UiMotion {
    private UiMotion() {}

    public static float blend(double seconds, double response) {
        return (float)-Math.expm1(-Math.max(0, seconds) / response);
    }
    public static float follow(float value, float target, float blend) {
        if (blend >= 1 || Float.isNaN(value)) return target;
        float next = value + (target-value)*blend;
        return Math.abs(next-target)<.002f ? target : next;
    }
    public static float mix(float from, float to, float f) { return from + (to-from)*f; }
    public static int color(int from, int to, float t) {
        if (from==to || t>=1) return to;
        if (t<=0) return from;
        int out=0;
        for (int shift=0; shift<=24; shift+=8)
            out |= Math.round(mix((from>>>shift)&255,(to>>>shift)&255,t)) << shift;
        return out;
    }

    /** Retargetable colour path with an exact final value even for a one-byte shift. */
    public static final class Tint {
        private int source, destination;
        private float fraction;
        private boolean ready;
        public int step(int requested, float blend) {
            if (!ready || blend>=1) {
                source = destination = requested;
                fraction = 1;
                ready = true;
            } else if (destination != requested) {
                source = color(source,destination,fraction);
                destination = requested;
                fraction = 0;
            }
            fraction = follow(fraction,1,blend);
            return color(source,destination,fraction);
        }
    }

    public static final class Label {
        private String text, previous;
        private float progress = 1;
        public float step(String target, float blend) {
            if (!java.util.Objects.equals(target,text)) {
                previous = text;
                text = target;
                progress = previous == null ? 1 : 0;
            }
            progress = follow(progress,1,blend);
            if (progress == 1) previous = null;
            return progress;
        }
        public String previous() { return previous; }
    }
}
