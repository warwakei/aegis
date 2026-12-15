package rich.screens.hud;

import rich.Initialization;
import rich.client.draggables.AbstractHudElement;
import rich.modules.impl.render.Hud;
import rich.util.render.font.Font;
import rich.util.render.font.Fonts;
import rich.util.render.pipeline.SignalPipeline;
import rich.util.sounds.MusicSession;

abstract class LiveWidget extends AbstractHudElement {
    LiveWidget(String name, int x, int y, int width, int height, boolean movable) {
        super(name, x, y, width, height, movable);
        startAnimation();
    }

    protected final int viewWidth() { return mc.getWindow().getFramebufferWidth()/2; }
    protected final int viewHeight() { return mc.getWindow().getFramebufferHeight()/2; }
    protected final void clampPosition() {
        // Scale and viewport clipping belong to the transient pose in Experimental.
        if (HudStyle.experimental()) return;
        x = Math.clamp(x, 0, Math.max(0, viewWidth() - width));
        y = Math.clamp(y, 0, Math.max(0, viewHeight() - height));
    }

    protected static int fade(int color, float alpha) {
        return (Math.round((color >>> 24) * Math.clamp(alpha,0,1)) << 24) | (color & 0xFFFFFF);
    }

    protected static int accent(Hud hud, MusicSession music) {
        if (hud.albumTint.isValue() && music != null && music.cover != null && music.cover.accent() != 0)
            return music.cover.accent();
        return hud.experimental() ? HudStyle.accent(hud) | 0xFF000000 : 0xFF90B6FF;
    }

    protected static int secondary(Hud hud) {
        return hud.experimental() ? HudStyle.secondary(hud) : 0xFF84E4FC;
    }

    protected static String fit(Font font, String text, float width, float size) {
        return LiveLabel.fit(text,width,t -> font.getWidth(t,size));
    }

    protected static SignalPipeline signal() {
        return Initialization.getInstance().getManager().getRenderCore().signal();
    }

    protected static void right(String label, float x, float y, float size, int color) {
        Fonts.REGULARNEW.draw(label, x - Fonts.REGULARNEW.getWidth(label,size), y, size, color);
    }

    protected static String clock(double seconds) {
        int n = (int)Math.max(0,seconds);
        return (n/60) + ":" + (n%60 < 10 ? "0" : "") + n%60;
    }

    protected static final class Meter {
        final float[] values;
        private long last;
        private MusicSession previous;
        Meter(int n) { values = new float[n]; }
        void update(MusicSession song, float gain, boolean reduced) {
            update(song, gain, reduced, LiveMusic.levels(song));
        }
        void update(MusicSession song, float gain, boolean reduced, float[] bins) {
            long now = System.nanoTime();
            float dt = Math.min(.12f, (now-last)*1e-9f);
            last = now;
            if (previous != song) java.util.Arrays.fill(values,0);
            previous = song;
            for (int i = 0; i < values.length; i++) {
                float target = 0;
                if (bins != null) {
                    int start = i*bins.length/values.length, end = (i+1)*bins.length/values.length;
                    for (int j=start; j<end; j++) target = Math.max(target, bins[j]);
                }
                target = Math.min(1, target * gain);
                float rate = reduced ? 5 : target > values[i] ? 32 : 9;
                values[i] += (target-values[i]) * (1-(float)Math.exp(-rate*dt));
            }
        }
    }
}
