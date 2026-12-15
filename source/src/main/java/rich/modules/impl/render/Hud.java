package rich.modules.impl.render;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.ModuleStructure;
import rich.modules.module.setting.implement.*;
import rich.util.Instance;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Hud extends ModuleStructure {
    public static Hud getInstance() {
        return Instance.get(Hud.class);
    }

    public MultiSelectSetting interfaceSettings = new MultiSelectSetting("ÃƒÂÃ‚Â­ÃƒÂÃ‚Â»ÃƒÂÃ‚ÂµÃƒÂÃ‚Â¼ÃƒÂÃ‚ÂµÃƒÂÃ‚Â½Ãƒâ€˜Ã¢â‚¬Å¡Ãƒâ€˜Ã¢â‚¬Â¹", "ÃƒÂÃ‚ÂÃƒÂÃ‚Â°Ãƒâ€˜Ã‚ÂÃƒâ€˜Ã¢â‚¬Å¡Ãƒâ€˜Ã¢â€šÂ¬ÃƒÂÃ‚Â¾ÃƒÂÃ‚Â¹ÃƒÂÃ‚ÂºÃƒÂÃ‚Â° Ãƒâ€˜Ã‚ÂÃƒÂÃ‚Â»ÃƒÂÃ‚ÂµÃƒÂÃ‚Â¼ÃƒÂÃ‚ÂµÃƒÂÃ‚Â½Ãƒâ€˜Ã¢â‚¬Å¡ÃƒÂÃ‚Â¾ÃƒÂÃ‚Â² ÃƒÂÃ‚Â¸ÃƒÂÃ‚Â½Ãƒâ€˜Ã¢â‚¬Å¡ÃƒÂÃ‚ÂµÃƒâ€˜Ã¢â€šÂ¬Ãƒâ€˜Ã¢â‚¬Å¾ÃƒÂÃ‚ÂµÃƒÂÃ‚Â¹Ãƒâ€˜Ã‚ÂÃƒÂÃ‚Â°")
            .value("Watermark",
                    "TPS",
                    "HotKeys",
                    "Potions",
                    "Staff",
                    "test",
                    "TargetHud",
//                    "CoolDowns",
//                    "Inventory",
                    "Coords",
                    "BPS",
                    "Notifications")

            .selected("Watermark",
                    "TPS",
                    "HotKeys",
                    "Potions",
                    "Staff",
                    "TargetHud",
//                    "CoolDowns",
//                    "Inventory",
                    "Coords",
                    "BPS",
                    "Notifications");

    public BooleanSetting showBps = new BooleanSetting("Show BPS", "ÃƒÂÃ…Â¸ÃƒÂÃ‚Â¾ÃƒÂÃ‚ÂºÃƒÂÃ‚Â°ÃƒÂÃ‚Â·Ãƒâ€˜Ã¢â‚¬Â¹ÃƒÂÃ‚Â²ÃƒÂÃ‚Â°Ãƒâ€˜Ã¢â‚¬Å¡Ãƒâ€˜Ã…â€™ ÃƒÂÃ‚Â±ÃƒÂÃ‚Â»ÃƒÂÃ‚Â¾ÃƒÂÃ‚ÂºÃƒÂÃ‚Â¸ ÃƒÂÃ‚Â² Ãƒâ€˜Ã‚ÂÃƒÂÃ‚ÂµÃƒÂÃ‚ÂºÃƒâ€˜Ã†â€™ÃƒÂÃ‚Â½ÃƒÂÃ‚Â´Ãƒâ€˜Ã†â€™")
            .setValue(true)
            .visible(() -> interfaceSettings.isSelected("BPS"));

    public BooleanSetting showTps = new BooleanSetting("Show TPS", "ÃƒÂÃ…Â¸ÃƒÂÃ‚Â¾ÃƒÂÃ‚ÂºÃƒÂÃ‚Â°ÃƒÂÃ‚Â·Ãƒâ€˜Ã¢â‚¬Â¹ÃƒÂÃ‚Â²ÃƒÂÃ‚Â°Ãƒâ€˜Ã¢â‚¬Å¡Ãƒâ€˜Ã…â€™ TPS ÃƒÂÃ‚Â² Watermark")
            .setValue(true)
            .visible(() -> interfaceSettings.isSelected("TPS"));

    public final MultiSelectSetting widgets = new MultiSelectSetting("Widgets", "")
            .value("Dynamic Island", "Visualizer", "Performance Profiler")
            .selected("Dynamic Island", "Visualizer", "Performance Profiler");
    public final SliderSettings motionSpeed = new SliderSettings("HUD Motion Speed", "").range(50,200).setValue(100)
            .visible(this::experimental);
    public final SliderSettings widgetScale = new SliderSettings("HUD Scale", "").range(75,140).setValue(100)
            .visible(this::experimental);
    public final BooleanSetting reducedMotion = new BooleanSetting("Reduce Motion", "").setValue(false);
    private boolean musicWidget() {
        return widgets.isSelected("Dynamic Island") || widgets.isSelected("Visualizer");
    }
    public final BooleanSetting systemMedia = new BooleanSetting("Windows Media", "").setValue(true)
            .visible(this::musicWidget);
    public final BooleanSetting systemSpectrum = new BooleanSetting("Windows Spectrum", "Use the default output mix for Windows media").setValue(true)
            .visible(() -> systemMedia.isValue() && musicWidget());
    public final BooleanSetting mixFallback = new BooleanSetting("Visualizer Mix", "Show system output even without Windows track metadata").setValue(false)
            .visible(() -> systemMedia.isValue() && systemSpectrum.isValue() && widgets.isSelected("Visualizer"));
    public final BooleanSetting islandScroll = new BooleanSetting("Scroll Titles", "").setValue(true)
            .visible(() -> widgets.isSelected("Dynamic Island"));
    public final BooleanSetting islandProgress = new BooleanSetting("Mini Progress", "").setValue(true)
            .visible(() -> widgets.isSelected("Dynamic Island"));
    public final BooleanSetting islandAlerts = new BooleanSetting("Island Alerts", "").setValue(true)
            .visible(() -> widgets.isSelected("Dynamic Island"));
    public final SliderSettings islandHold = new SliderSettings("Expand Seconds", "").range(1, 12).setValue(4)
            .visible(() -> widgets.isSelected("Dynamic Island"));
    public final SliderSettings islandTop = new SliderSettings("Island Offset", "").range(0, 100).setValue(7)
            .visible(() -> widgets.isSelected("Dynamic Island"));
    public final BooleanSetting albumTint = new BooleanSetting("Album Accent", "").setValue(true)
            .visible(() -> widgets.isSelected("Dynamic Island") || widgets.isSelected("Visualizer"));
    public final SelectSetting spectrum = new SelectSetting("Spectrum", "")
            .value("Bars", "Mirror", "Curve").selected("Mirror").visible(() -> widgets.isSelected("Visualizer"));
    public final SliderSettings sensitivity = new SliderSettings("Gain", "").range(0.3f, 2f).setValue(1f)
            .visible(this::musicWidget);
    public final BooleanSetting gpuTiming = new BooleanSetting("GPU Timings", "").setValue(true)
            .visible(() -> widgets.isSelected("Performance Profiler"));
    public final SelectSetting profilePage = new SelectSetting("Profile Page", "")
            .value("Events", "CPU", "Shaders").visible(() -> widgets.isSelected("Performance Profiler"));
    public final SliderSettings topRows = new SliderSettings("Profiler Rows", "").range(1, 6).setValue(3)
            .visible(() -> widgets.isSelected("Performance Profiler"));
    public final rich.modules.module.setting.Setting[] live = {widgets, reducedMotion, motionSpeed, widgetScale, systemMedia, systemSpectrum, mixFallback, islandScroll, islandProgress, islandAlerts, islandHold,
            islandTop, albumTint, spectrum, sensitivity, gpuTiming, profilePage, topRows};

    public final rich.modules.module.setting.implement.SelectSetting mode =
            new rich.modules.module.setting.implement.SelectSetting("Style", "").value("Classic", "Experimental").selected("Classic");
    public final BooleanSetting hideOnDropdown = new BooleanSetting("Hide in Experimental GUI", "")
            .setValue(true).visible(this::experimental);
    public final rich.util.render.GlassAppearance glass = new rich.util.render.GlassAppearance(true);
    public final rich.modules.module.setting.implement.ColorSetting glassTint =
            new rich.modules.module.setting.implement.ColorSetting("HUD Glass Tint", "").value(0xE5171521).visible(this::experimental);
    public final rich.modules.module.setting.implement.ColorSetting glassAccent =
            new rich.modules.module.setting.implement.ColorSetting("HUD Glass Accent", "").value(0xFFC2A1F9).visible(this::experimental);
    public final rich.modules.module.setting.implement.ColorSetting glassHeader =
            new rich.modules.module.setting.implement.ColorSetting("HUD Glass Highlight", "").value(0xFA514068).visible(this::experimental);

    public final rich.util.render.GlassTheme.Picker palette = new rich.util.render.GlassTheme.Picker();
    private final java.util.Map<rich.modules.module.setting.Setting, java.util.function.Supplier<Boolean>> conditions =
            new java.util.IdentityHashMap<>();

    public boolean visibleInPanel(rich.modules.module.setting.Setting setting) {
        var test = conditions.get(setting);
        return experimental() && (test == null || test.get());
    }

    public int panelColor() { return palette.custom() ? glassTint.getColor() : palette.theme().panel(); }
    public int accentColor() { return palette.custom() ? glassAccent.getColor() : palette.theme().accent(); }
    public int headerColor() { return palette.custom() ? glassHeader.getColor() : palette.theme().start(); }
    public int headerEnd() { return palette.custom() ? glassHeader.getColor() : palette.theme().end(); }

    public boolean experimental() {
        return mode.isSelected("Experimental");
    }

    public Hud() {
        super("Hud", ModuleCategory.RENDER);
        settings(mode, interfaceSettings, showBps, showTps, hideOnDropdown, glassTint, glassAccent, glassHeader);
        settings(palette);
        settings(live);
        settings(glass.settings(this::experimental));
        // Keep the original settings and config keys. Only their menu location changes.
        for (var setting : settings()) {
            if (setting == mode) continue;
            var condition = setting.getVisible();
            conditions.put(setting, condition);
            setting.setVisible(() -> !experimental() && setting != palette && (condition == null || condition.get()));
        }
        rich.util.config.impl.InterfaceDefaults.hud(this);
        getHideFromKeybinds().setVisible(() -> !experimental());
    }
}

