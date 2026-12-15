package rich.screens.hud;

import rich.Initialization;
import rich.modules.impl.render.Hud;
import rich.screens.clickgui.theme.ClickGuiPalette;
import rich.util.render.pipeline.BlurPipeline;
import rich.util.render.Render2D;

import java.awt.*;

public final class HudStyle {

    public enum Variant {
        DEFAULT,
        SOFT,
        ACCENT,
        DENSE,
        GLOW,
        AMOLED
    }

    private static Hud experimentalHud;
    private static boolean darkCapsule;
    private static long last;
    private static float motion = 1, flex, themed = Float.NaN;
    private static final rich.util.animations.UiMotion.Tint[] tones = java.util.stream.Stream
            .generate(rich.util.animations.UiMotion.Tint::new).limit(7).toArray(rich.util.animations.UiMotion.Tint[]::new);
    private static final int[] colors = new int[7];

    public static void interaction(float amount) { flex = amount; }
    static float blend() { return experimentalHud == null ? 1 : motion; }
    static float speed() { return experimentalHud == null ? 1 : experimentalHud.motionSpeed.getValue()/100f; }
    static boolean reduced() { return experimentalHud!=null && experimentalHud.reducedMotion.isValue(); }
    static boolean experimental() { return experimentalHud!=null; }
    static boolean animated() { return experimentalHud != null && !experimentalHud.reducedMotion.isValue(); }
    static float follow(float current,float target) {
        return rich.util.animations.UiMotion.follow(current,target,blend());
    }
    static int accent(Hud hud) { return experimentalHud == null ? hud.accentColor() : colors[1]; }
    static int secondary(Hud hud) { return experimentalHud == null ? hud.accentColor() : colors[5]; }

    private static BlurPipeline backdrop;

    public static void begin(Hud hud) {
        if (!hud.experimental()) return;
        experimentalHud = hud;
        long now = System.nanoTime();
        motion = hud.reducedMotion.isValue() || last==0 ? 1 :
                rich.util.animations.UiMotion.blend((now-last)*1e-9*hud.motionSpeed.getValue()/100,.070);
        last = now;
        var theme = hud.palette.theme();
        themed = follow(themed,theme == null ? 0 : 1);
        int[] requested = {hud.panelColor(),hud.accentColor(),hud.headerColor(),hud.headerEnd(),
                theme==null?0xFFF9F9FF:theme.ink(),theme==null?0xFF84E4FC:theme.secondary(),
                theme==null?0xFFAAAAAA:theme.accent()};
        for (int i=0;i<tones.length;i++) colors[i] = tones[i].step(requested[i],motion);
        if (!hud.glass.samplesWorld()) return;
        var renderer = Initialization.getInstance().getManager().getRenderCore();
        if (renderer.getBlurPipeline().captureBackdrop(renderer.getKawaseBlurPipeline(),
                hud.glass.kawase.getInt(), hud.glass.kawaseSpread.getValue())) {
            backdrop = renderer.getBlurPipeline();
        }
    }

    // HudManager scopes this to HUD drawing. Preserve status colors and text alpha.
    public static int themedText(int color) {
        if (darkCapsule || experimentalHud == null) return color;
        if (themed == 0) return color;
        int r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255;
        int min = Math.min(r, Math.min(g, b));
        if (min < 100 || Math.max(r, Math.max(g, b)) - min > 48) return color;
        int rgb = min < 185 ? colors[6] : colors[4];
        return rich.util.animations.UiMotion.color(color,(color & 0xFF000000) | (rgb & 0xFFFFFF),themed);
    }

    public static void end() {
        darkCapsule = false;
        experimentalHud = null;
        backdrop = null;
    }

    private static int alpha(int color, float weight) {
        return ((int) ((color >>> 24) * Math.clamp(weight, 0, 1)) << 24) | (color & 0xFFFFFF);
    }

    private static void experimentalPanel(float x, float y, float w, float h, float fade, float corner, float expansion) {
        Hud hud = experimentalHud;
        var look = hud.glass;
        float opacity = fade * look.opacity.getValue();
        corner = Math.min(corner, Math.min(w, h) / 2);
        if (expansion > 0) {
            Render2D.rect(x - 2, y + 3, w + 4, h + 2, alpha(0x54000000, opacity * look.depth.getValue() * expansion), corner + 2);
        }
        Render2D.rect(x - 1, y + 2, w + 2, h + 1, alpha(0x65000000, opacity * look.depth.getValue()), corner + 1);
        if (backdrop != null) {
            look.flex(expansion+flex);
            backdrop.drawBackdropGlass(x, y, w, h, corner, look.frost.getValue(),
                    colors[0], opacity, look);
        } else {
            Render2D.rect(x, y, w, h, alpha(colors[0], opacity), corner);
        }
        int upper = alpha(colors[2], opacity * look.highlight.getValue() * 0.6f);
        int lower = alpha(colors[2], opacity * look.highlight.getValue() * 0.05f);
        int right = alpha(colors[3], opacity * look.highlight.getValue() * 0.6f);
        int bottom = alpha(colors[3], opacity * look.highlight.getValue() * 0.05f);
        Render2D.gradientRect(x, y, w, h, new int[]{upper, right, bottom, lower}, corner);
        if (look.outline.getValue() > 0) {
            Render2D.outline(x, y, w, h, look.outline.getValue(),
                    alpha(colors[1], opacity * look.rim.getValue()), corner);
        }
        if (!hud.reducedMotion.isValue()) look.drawSweep(x, y, w, h, corner, colors[1], opacity);
        if (look.innerRim.isValue() && w > 2 && h > 2) {
            Render2D.outline(x + 1, y + 1, w - 2, h - 2, 0.35f,
                    alpha(colors[1], opacity * 0.18f), Math.max(0, corner - 1));
        }
    }

    static void darkCapsule(boolean value) { darkCapsule = value; }

    static void capsule(float x, float y, float w, float h, float corner, float opacity, float expansion) {
        if (experimentalHud != null) experimentalPanel(x, y, w, h, opacity, corner, expansion);
        else panel(x, y, w, h, corner, opacity, Variant.AMOLED);
    }

    static void heading(String text, float x, float y, int color) {
        if (experimentalHud != null) rich.util.render.font.Fonts.JOSEFIN.draw(text, x, y - 1, 9f, color);
        else rich.util.render.font.Fonts.BOLD.draw(text, x, y, 6, color);
    }

    private HudStyle() {}

    public static float alphaMulFrom255(int alpha255) {
        return Math.max(0f, Math.min(1f, alpha255 / 255.0f));
    }

    public static void panel(float x, float y, float w, float h, float radius, float alphaMul) {
        panel(x, y, w, h, radius, alphaMul, Variant.DEFAULT);
    }

    public static void panel(float x, float y, float w, float h, float radius, float alphaMul, Variant variant) {
        if (alphaMul <= 0.01f) return;

        if (experimentalHud != null) {
            experimentalPanel(x, y, w, h, alphaMul, experimentalHud.glass.radius.getValue(), 0);
            return;
        }

        int baseMain = ClickGuiPalette.bgMain(alphaMul);
        int baseElevated = ClickGuiPalette.bgElevated(alphaMul);

        int c0 = baseElevated;
        int c1 = baseMain;
        int c2 = baseMain;
        int c3 = baseElevated;
        int border = ClickGuiPalette.border(alphaMul);

        if (variant == Variant.SOFT) {
            c0 = brighten(baseElevated, 0.05f);
            c1 = brighten(baseMain, 0.03f);
            c2 = brighten(baseMain, 0.01f);
            c3 = brighten(baseElevated, 0.02f);
            border = ClickGuiPalette.borderSubtle(alphaMul);
        } else if (variant == Variant.ACCENT) {
            c0 = tint(baseElevated, 0x6A8CFF, 0.15f);
            c1 = tint(baseMain, 0x2EE6D6, 0.10f);
            c2 = tint(baseMain, 0xE97BFF, 0.10f);
            c3 = tint(baseElevated, 0x6A8CFF, 0.13f);
            border = tint(ClickGuiPalette.border(alphaMul), 0x82B0FF, 0.30f);
        } else if (variant == Variant.DENSE) {
            c0 = darken(baseElevated, 0.20f);
            c1 = darken(baseMain, 0.18f);
            c2 = darken(baseMain, 0.12f);
            c3 = darken(baseElevated, 0.10f);
            border = tint(ClickGuiPalette.border(alphaMul), 0x5280B8, 0.15f);
        } else if (variant == Variant.GLOW) {
            c0 = tint(baseElevated, 0x6A8CFF, 0.08f);
            c1 = tint(baseMain, 0x6A8CFF, 0.05f);
            c2 = tint(baseMain, 0xB877D8, 0.05f);
            c3 = tint(baseElevated, 0x3ECFBA, 0.06f);
            border = tint(ClickGuiPalette.border(alphaMul), 0x6A9CFF, 0.35f);
        } else if (variant == Variant.AMOLED) {
            c0 = tint(baseElevated, 0x6A9CFF, 0.04f);
            c1 = baseMain;
            c2 = baseMain;
            c3 = tint(baseElevated, 0x3ECFBA, 0.03f);
            border = tint(ClickGuiPalette.border(alphaMul), 0x6A9CFF, 0.18f);
        }

        Render2D.gradientRect(x, y, w, h, new int[]{c0, c1, c2, c3}, radius);
        Render2D.outline(x, y, w, h, 0.8f, border, radius);

        // у глоу версии мягкая рамка
        if (variant == Variant.GLOW) {
            Render2D.outline(x - 1, y - 1, w + 2, h + 2, 2.5f, ClickGuiPalette.accentGlow(alphaMul * 0.5f), radius + 1);
        }
    }

    public static void inset(float x, float y, float w, float h, float radius, float alphaMul) {
        inset(x, y, w, h, radius, alphaMul, Variant.DEFAULT);
    }

    public static void inset(float x, float y, float w, float h, float radius, float alphaMul, Variant variant) {
        if (alphaMul <= 0.01f) return;
        if (experimentalHud != null) {
            var look = experimentalHud.glass;
            float opacity = alphaMul * look.opacity.getValue();
            float corner = Math.min(radius, look.radius.getValue());
            Render2D.rect(x, y, w, h, alpha(colors[1],
                    opacity * look.inset.getValue()), corner);
            if (look.outline.getValue() > 0) {
                Render2D.outline(x, y, w, h, look.outline.getValue(),
                        alpha(colors[1], opacity * look.rim.getValue() * 0.55f), corner);
            }
            return;
        }

        int inset = ClickGuiPalette.panelInset(alphaMul);
        int border = ClickGuiPalette.borderSubtle(alphaMul);

        if (variant == Variant.SOFT) {
            inset = brighten(inset, 0.06f);
        } else if (variant == Variant.ACCENT) {
            inset = tint(inset, 0x7DA7FF, 0.15f);
            border = tint(border, 0x7DA7FF, 0.28f);
        } else if (variant == Variant.DENSE) {
            inset = darken(inset, 0.16f);
            border = darken(border, 0.14f);
        } else if (variant == Variant.GLOW) {
            inset = tint(inset, 0x7DA7FF, 0.10f);
            border = tint(border, 0x6A9CFF, 0.25f);
        } else if (variant == Variant.AMOLED) {
            inset = tint(inset, 0x6A9CFF, 0.06f);
            border = tint(border, 0x6A9CFF, 0.14f);
        }

        Render2D.rect(x, y, w, h, inset, radius);
        Render2D.outline(x, y, w, h, 0.6f, border, radius);
    }

    private static int brighten(int color, float amount) {
        return shift(color, amount);
    }

    private static int darken(int color, float amount) {
        return shift(color, -amount);
    }

    private static int shift(int color, float amount) {
        int a = (color >>> 24) & 0xFF;
        int r = (color >>> 16) & 0xFF;
        int g = (color >>> 8) & 0xFF;
        int b = color & 0xFF;

        int rr = clamp((int) (r + 255f * amount));
        int gg = clamp((int) (g + 255f * amount));
        int bb = clamp((int) (b + 255f * amount));
        return (a << 24) | (rr << 16) | (gg << 8) | bb;
    }

    private static int tint(int color, int tintRgb, float strength) {
        int a = (color >>> 24) & 0xFF;
        int r = (color >>> 16) & 0xFF;
        int g = (color >>> 8) & 0xFF;
        int b = color & 0xFF;

        int tr = (tintRgb >>> 16) & 0xFF;
        int tg = (tintRgb >>> 8) & 0xFF;
        int tb = tintRgb & 0xFF;

        int rr = clamp((int) (r + (tr - r) * strength));
        int gg = clamp((int) (g + (tg - g) * strength));
        int bb = clamp((int) (b + (tb - b) * strength));
        return (a << 24) | (rr << 16) | (gg << 8) | bb;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
