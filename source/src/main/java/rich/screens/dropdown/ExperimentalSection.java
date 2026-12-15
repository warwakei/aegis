package rich.screens.dropdown;

import rich.modules.impl.render.Hud;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.Setting;
import rich.modules.module.setting.implement.ColorSetting;
import rich.modules.module.setting.implement.GroupSetting;
import rich.util.render.GlassTheme;

/** UI-only grouping. The underlying modules still own and serialize all values. */
final class ExperimentalSection extends ModuleStructure {
    private final Hud hud;
    private final GlassTheme.Picker picker;
    private final GroupSetting appearance = new GroupSetting("Appearance", "");
    private final GroupSetting theme = new GroupSetting("Theme", "");
    private final GroupSetting live = new GroupSetting("Live HUD", "");
    private final GroupSetting other = new GroupSetting("Other", "");

    ExperimentalSection(DropdownAppearance gui) {
        super("GUI", ModuleCategory.MISC);
        hud = null;
        picker = gui.palette;
        theme.settings(picker, gui.accent, gui.surface, gui.header, gui.text, gui.backdrop);
        other.settings(gui.animations, gui.speed, gui.style, gui.counts, gui.icons, gui.descriptions);
        group(gui);
    }

    ExperimentalSection(Hud hud) {
        super("HUD", ModuleCategory.MISC);
        this.hud = hud;
        picker = hud.palette;
        theme.settings(picker, hud.glassTint, hud.glassAccent, hud.glassHeader);
        other.settings(hud.interfaceSettings, hud.showBps, hud.showTps, hud.hideOnDropdown, hud.getHideFromKeybinds());
        live.settings(hud.live);
        group(hud);
    }

    private void group(ModuleStructure owner) {
        for (Setting s : owner.settings()) {
            if (hud != null && (s == hud.mode || live.getSubSettings().contains(s))) continue;
            if (!theme.getSubSettings().contains(s) && !other.getSubSettings().contains(s)) appearance.settings(s);
        }
        if (hud == null) settings(appearance, theme, other);
        else settings(appearance, theme, live, other);
    }

    boolean available() { return hud == null || hud.experimental(); }

    boolean visible(Setting setting) {
        if (setting instanceof ColorSetting && !picker.custom()) return false;
        return hud == null ? setting.isVisible() : hud.visibleInPanel(setting);
    }

    String label(Setting setting) {
        if (hud != null && setting == hud.interfaceSettings) return "Elements";
        if (hud != null && setting == hud.getHideFromKeybinds()) return "Скрыть в Keybinds";
        if (hud != null && setting == hud.hideOnDropdown) return "Hide in dropdown";
        return setting.getName();
    }

    GlassTheme.Picker themePicker(GroupSetting group) {
        return group == theme ? picker : null;
    }

    void toggle(GroupSetting group) {
        boolean expand = !group.isValue();
        for (var item : settings()) ((GroupSetting) item).setValue(item == group && expand);
    }
}
