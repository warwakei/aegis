package rich.screens.dropdown;

import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.*;
import rich.util.animations.UiMotion;
import rich.util.render.font.Font;
import rich.util.render.font.Fonts;

public final class DropdownAppearance extends ModuleStructure {
    static final DropdownAppearance INSTANCE = new DropdownAppearance();

    final rich.util.render.GlassAppearance glass = new rich.util.render.GlassAppearance();
    final BooleanSetting animations = new BooleanSetting("Animations", "").setValue(true);
    final SelectSetting font = new SelectSetting("Font", "").value("Regular", "Bold", "Default");
    final SliderSettings size = new SliderSettings("Size", "").range(90, 120).setValue(104);
    final rich.util.render.GlassTheme.Picker palette = new rich.util.render.GlassTheme.Picker();
    final ColorSetting accent = new ColorSetting("Accent", "").value(0xFFC2A1F9);
    final ColorSetting surface = new ColorSetting("Panels", "").value(0xE5171521);
    final ColorSetting header = new ColorSetting("Headers", "").value(0xFA514068);
    final ColorSetting text = new ColorSetting("Text", "").value(0xFFF4EDFF);
    final ColorSetting backdrop = new ColorSetting("Backdrop", "").value(0x4C060810);
    final SliderSettings speed = new SliderSettings("Animation Speed", "").range(50, 200).setValue(100);
    final SelectSetting style = new SelectSetting("Animation Style", "").value("Ease out", "Smoothstep", "Linear");

    final SliderSettings activeFill = new SliderSettings("Active Fill", "").range(0f, 0.8f).setValue(0.29f);
    final SliderSettings hoverFill = new SliderSettings("Hover Fill", "").range(0f, 0.6f).setValue(0.16f);
    final SelectSetting counts = new SelectSetting("Category Count", "").value("Total", "Active / Total", "Hidden").selected("Active / Total");

    final SliderSettings pointerLight = new SliderSettings("Cursor Light", "").range(0f, 1f).setValue(0.7f);
    final BooleanSetting icons = new BooleanSetting("Category Icons", "").setValue(true);
    final BooleanSetting josefin = new BooleanSetting("Josefin Headers", "").setValue(true);
    final BooleanSetting descriptions = new BooleanSetting("Descriptions", "").setValue(true);

    private DropdownAppearance() {
        super("Appearance", "ExperimentalGUI appearance", ModuleCategory.MISC);
        settings(animations, font, size, palette, accent, surface, header, text, backdrop, speed, style, activeFill, hoverFill, counts, josefin, icons, descriptions, pointerLight);
        settings(glass.settings(() -> true));
        rich.util.config.impl.InterfaceDefaults.gui(settings());
    }

    public static java.util.List<rich.modules.module.setting.Setting> configSettings() {
        return INSTANCE.settings();
    }

    private final UiMotion.Tint[] tones = java.util.stream.Stream.generate(UiMotion.Tint::new)
            .limit(7).toArray(UiMotion.Tint[]::new);
    private final int[] rendered = new int[7];
    private boolean ready;
    private float displaySize = Float.NaN;
    void animatePalette(float blend) {
        Font next = selectedFont();
        if (next != activeFont) {
            previousFont = activeFont;
            activeFont = next;
            fontProgress = previousFont == null ? 1 : 0;
        }
        fontProgress = UiMotion.follow(fontProgress,1,blend);
        if (fontProgress == 1) previousFont = null;
        displaySize = UiMotion.follow(displaySize,size.getValue(),blend);
        var t = palette.theme();
        int[] target = palette.custom()
                ? new int[]{accent.getColor(),accent.getColor(),surface.getColor(),header.getColor(),header.getColor(),text.getColor(),backdrop.getColor()}
                : new int[]{t.accent(),t.secondary(),t.panel(),t.start(),t.end(),t.ink(),opacity(t.panel(),.31f)};
        for(int i=0;i<tones.length;i++) rendered[i] = tones[i].step(target[i],blend);
        ready = true;
    }
    float displaySize() { return ready ? displaySize : size.getValue(); }

    int accentColor() { return ready ? rendered[0] : palette.custom() ? accent.getColor() : palette.theme().accent(); }
    int secondaryColor() { return ready ? rendered[1] : palette.custom() ? accent.getColor() : palette.theme().secondary(); }
    int panelColor() { return ready ? rendered[2] : palette.custom() ? surface.getColor() : palette.theme().panel(); }
    int headerColor() { return ready ? rendered[3] : palette.custom() ? header.getColor() : palette.theme().start(); }
    int headerEnd() { return ready ? rendered[4] : palette.custom() ? header.getColor() : palette.theme().end(); }
    int ink() { return ready ? rendered[5] : palette.custom() ? text.getColor() : palette.theme().ink(); }
    int dim() { return opacity(ink(), 0.75f); }
    int veil() { return ready ? rendered[6] : palette.custom() ? backdrop.getColor() : opacity(panelColor(), 0.31f); }

    public static int menuAccent() {
        return INSTANCE.palette.custom() ? INSTANCE.accent.getColor() : INSTANCE.palette.theme().accent();
    }

    public static int menuSecondary() {
        return INSTANCE.palette.custom() ? INSTANCE.header.getColor() : INSTANCE.palette.theme().secondary();
    }

    public static boolean theme(String value) {
        return rich.command.SetOptions.theme(INSTANCE.palette, value);
    }

    private Font activeFont, previousFont;
    private float fontProgress;
    private final Font transition = new Font("transition") {
        @Override public void draw(String text, float x, float y, float size, int color) {
            previousFont.draw(text,x,y-fontProgress,size,opacity(color,1-fontProgress));
            activeFont.draw(text,x,y+1-fontProgress,size,opacity(color,fontProgress));
        }

        @Override public float getWidth(String text, float size) {
            return UiMotion.mix(previousFont.getWidth(text,size),activeFont.getWidth(text,size),fontProgress);
        }
    };

    Font typeface() {
        return previousFont == null ? selectedFont() : transition;
    }

    private Font selectedFont() {
        return switch (font.getSelected()) {
            case "Bold" -> Fonts.BOLD;
            case "Default" -> Fonts.DEFAULT;
            default -> Fonts.REGULARNEW;
        };
    }

    float ease(float progress) {
        return switch (style.getSelected()) {
            case "Linear" -> progress;
            case "Smoothstep" -> progress * progress * (3 - 2 * progress);
            default -> 1 - (float) Math.pow(1 - progress, 3);
        };
    }

    static int opacity(int color, float alpha) {
        return ((int) ((color >>> 24) * Math.clamp(alpha, 0, 1)) << 24) | (color & 0xFFFFFF);
    }
}
