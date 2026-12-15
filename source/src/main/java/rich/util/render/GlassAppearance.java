package rich.util.render;

import rich.modules.module.setting.Setting;
import rich.modules.module.setting.implement.*;
import java.util.function.Supplier;

public final class GlassAppearance {
    private final boolean hud;
    public GlassAppearance() { this(false); }
    public GlassAppearance(boolean hud) { this.hud = hud; }
    public boolean rtEnabled() {
        return (hud ? rich.command.SetOptions.rtHud : rich.command.SetOptions.rtGui) && shaderMode() > 0;
    }

    public final SelectSetting material = new SelectSetting("Transparency", "").value("New LG", "Old LG", "Tint only");
    public final SliderSettings radius = slider("Rounding", 0f, 12f, 6);
    public final SliderSettings outline = slider("Outline Width", 0f, 2f, 0.72f);
    public final SliderSettings rim = slider("Rim Opacity", 0f, 1f, 0.68f);
    public final SliderSettings depth = slider("Shadow Opacity", 0f, 1f, 0.67f);
    public final SliderSettings frost = slider("Blur Radius", 1f, 16f, 4.2f);
    public final SliderSettings opacity = slider("Layer Opacity", 0f, 1f, 1);
    public final SliderSettings highlight = slider("Header Highlight", 0f, 1f, 0.9f);
    public final SliderSettings inset = slider("Settings Tile Opacity", 0f, 0.6f, 0.10f);
    public final BooleanSetting innerRim = new BooleanSetting("Inner Rim", "").setValue(true);
    public final SelectSetting quality = new SelectSetting("LG Quality", "").value("Low", "Balanced", "High", "MAX").selected("MAX");
    public final SliderSettings kawase = new SliderSettings("Kawase Passes", "").range(0, 5).setValue(3);
    public final SliderSettings kawaseSpread = slider("Kawase Spread", 0.5f, 2f, 0.62f);

    public final SliderSettings bend = slider("Refraction", 0f, 2f, 1.18f);
    public final SliderSettings bevel = slider("Lens Width", 0f, 2f, 1f);
    public final SliderSettings dispersion = slider("Dispersion", 0f, 3f, 0.84f);
    public final SliderSettings shine = slider("Specular", 0f, 2f, 1.14f);
    public final SliderSettings saturation = slider("Saturation", 0f, 2f, 1.22f);
    public final SliderSettings contrast = slider("Contrast", 0f, 2f, 1f);
    public final SliderSettings exposure = slider("Exposure", 0f, 2f, 1f);
    public final SliderSettings adaptive = slider("Adaptive Tint", 0f, 1f, 0.38f);
    public final SliderSettings grain = slider("Film Grain", 0f, 4f, 0.68f);
    public final SliderSettings light = slider("Light Angle", 0f, 360f, 243f);
    public final SliderSettings diffusion = slider("Edge Diffusion", 0f, 2f, 1.32f);
    public final SliderSettings jitter = slider("Sample Jitter", 0f, 2f, 1f);

    public final SliderSettings sweep = slider("Rim Sweep", 0f, 1f, 0.55f);
    public final SliderSettings period = slider("Sweep Seconds", 2f, 20f, 7f);

    public void drawSweep(float x, float y, float w, float h, float corner, int accent, float opacity) {
        float alpha = opacity * sweep.getValue();
        if (alpha <= 0 || outline.getValue() <= 0) return;
        long duration = (long) (Math.max(2f, period.getValue()) * 1_000_000_000L);
        float phase = (float) Math.floorMod(System.nanoTime(), duration) / duration;
        int color = (accent & 0xFFFFFF) | (Math.round((accent >>> 24) * Math.min(1, alpha)) << 24);
        Render2D.glowOutline(x, y, w, h, outline.getValue(), color, corner, phase, 0);
    }

    public final SliderSettings tint = slider("Glass Tint", 0f, 1f, 0.55f);
    public final SliderSettings detail = slider("Detail Diffusion", 0f, 1f, 0.76f);
    public final SliderSettings edgeShade = slider("Edge Shade", 0f, 1f, 0.47f);
    public final SliderSettings clarity = slider("Clear Core", 0f, 1f, 0.20f);
    private float lightX, lightY, lightPower, flex;

    /** 0 is resting glass. Negative values materialize, positive values expand. */
    public void flex(float value) {
        flex = Math.clamp(value, -1, 1);
    }

    public void pointer(float x, float y, float amount) {
        lightX = x;
        lightY = y;
        lightPower = amount;
    }

    public void writeOptics(java.nio.ByteBuffer buffer) {
        buffer.putFloat(bend.getValue()).putFloat(bevel.getValue()).putFloat(dispersion.getValue()).putFloat(shine.getValue());
        buffer.putFloat(saturation.getValue()).putFloat(contrast.getValue()).putFloat(exposure.getValue()).putFloat(adaptive.getValue());
        buffer.putFloat(grain.getValue()).putFloat(light.getValue()).putFloat(diffusion.getValue()).putFloat(jitter.getValue());
        buffer.putFloat(tint.getValue()).putFloat(detail.getValue()).putFloat(edgeShade.getValue()).putFloat(clarity.getValue());
        buffer.putFloat(lightX).putFloat(lightY).putFloat(lightPower).putFloat(flex);
    }

    private final ButtonSetting showcase = new ButtonSetting("Showcase", "Восстановить настройки стекла")
            .setButtonName("Apply").setRunnable(this::resetGlass);

    private void resetGlass() {
        GlassAppearance defaults = new GlassAppearance();
        Setting[] original = defaults.controls();
        Setting[] current = controls();
        for (int i = 0; i < current.length; i++) {
            if (current[i] instanceof SliderSettings value) value.setValue(((SliderSettings) original[i]).getValue());
            if (current[i] instanceof SelectSetting value) value.selected(((SelectSetting) original[i]).getSelected());
            if (current[i] instanceof BooleanSetting value) value.setValue(((BooleanSetting) original[i]).isValue());
        }
    }

    public Setting[] settings(Supplier<Boolean> visible) {
        Setting[] settings = controls();
        for (Setting setting : settings) setting.setVisible(visible);
        configure(visible);
        return settings;
    }

    private Setting[] controls() {
        return new Setting[]{showcase, material, tint, detail, edgeShade, clarity, radius, outline, rim, depth, frost, opacity, highlight, inset,
                innerRim, sweep, period, quality, kawase, kawaseSpread,
                bend, bevel, dispersion, shine, saturation, contrast, exposure, adaptive, grain, light, diffusion, jitter};
    }

    private void configure(Supplier<Boolean> visible) {
        for (Setting setting : new Setting[]{quality, frost, kawase, saturation, contrast, exposure, adaptive, grain})
            setting.setVisible(() -> visible.get() && samplesWorld());
        for (Setting setting : new Setting[]{tint, detail, edgeShade, clarity, bend, bevel, shine, light, diffusion})
            setting.setVisible(() -> visible.get() && material.isSelected("New LG"));
        period.setVisible(() -> visible.get() && sweep.getValue() > 0);
        dispersion.setVisible(() -> visible.get() && material.isSelected("New LG") && shaderMode() >= 3);
        jitter.setVisible(() -> visible.get() && samplesWorld() && quality.isSelected("MAX"));
        kawaseSpread.setVisible(() -> visible.get() && samplesWorld() && kawase.getInt() > 0);
    }

    public boolean samplesWorld() {
        return !material.isSelected("Tint only");
    }

    public int shaderMode() {
        int level = switch (quality.getSelected()) {
            case "Low" -> 1;
            case "Balanced" -> 2;
            case "MAX" -> 4;
            default -> 3;
        };
        return material.isSelected("Old LG") ? -level : level;
    }

    private static SliderSettings slider(String name, float min, float max, float value) {
        return new SliderSettings(name, "").range(min, max).setValue(value);
    }
}
