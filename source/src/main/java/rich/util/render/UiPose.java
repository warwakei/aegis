package rich.util.render;

/** Scoped transform for the immediate UI pipelines. Coordinates are in 2x HUD units.
 * Measuring a string never depends on the active pose. Hit tests use the same inverse. */
public record UiPose(float scale, float tx, float ty, float opacity) {
    public static final UiPose IDENTITY = new UiPose(1,0,0,1);
    // Only the render thread submits these UI primitives. No pose survives a draw scope.
    private static UiPose current = IDENTITY;
    public static UiPose current() { return current; }

    public static UiPose around(float cx, float cy, float scale, float dx, float dy, float opacity) {
        return new UiPose(scale, cx*(1-scale)+dx, cy*(1-scale)+dy, Math.clamp(opacity,0,1));
    }

    public float x(float x) { return x * scale + tx; }
    public float y(float y) { return y * scale + ty; }
    public double localX(double x) { return (x - tx) / scale; }
    public double localY(double y) { return (y - ty) / scale; }
    public int color(int argb) { return (argb & 0xFFFFFF) | (Math.round((argb >>> 24)*opacity) << 24); }
    public int[] colors(int[] values) {
        if (opacity == 1) return values;
        int[] copy = values.clone();
        for (int i=0; i<copy.length; i++) copy[i] = color(copy[i]);
        return copy;
    }
    public float[] sizes(float[] values) {
        if (scale == 1) return values;
        float[] copy = values.clone();
        for (int i=0; i<copy.length; i++) copy[i] *= scale;
        return copy;
    }

    /** Clamp the painted bounds, leaving saved widget anchors unchanged. */
    public UiPose within(float x, float y, float width, float height, float viewWidth, float viewHeight) {
        float left = x(x), top = y(y);
        float dx = Math.clamp(left,0,Math.max(0,viewWidth-width*scale))-left;
        float dy = Math.clamp(top,0,Math.max(0,viewHeight-height*scale))-top;
        return dx == 0 && dy == 0 ? this : new UiPose(scale,tx+dx,ty+dy,opacity);
    }

    public Scope push() {
        UiPose parent = current;
        current = parent == IDENTITY ? this :
                new UiPose(parent.scale*scale, parent.x(tx), parent.y(ty), parent.opacity*opacity);
        return new Scope(parent);
    }

    public static Scope fade(float alpha) {
        return new UiPose(1,0,0,Math.clamp(alpha,0,1)).push();
    }

    public record Scope(UiPose previous) implements AutoCloseable {
        @Override public void close() { current = previous; }
    }
}
