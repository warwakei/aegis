package rich.screens.dropdown;

import rich.util.render.GlassTheme;
import rich.util.render.Render2D;
import java.util.ArrayList;
import java.util.List;

final class ThemeMenu {
    private record Entry(String label, GlassTheme theme, boolean heading) {}
    private static final List<Entry> ROWS = entries();
    private static final int STEP = 12;
    static final int HEIGHT = STEP * ROWS.size();

    private static List<Entry> entries() {
        List<Entry> rows = new ArrayList<>();
        rows.add(new Entry("Custom", null, false));
        String family = "";
        for (GlassTheme theme : GlassTheme.ALL) {
            if (!family.equals(theme.family())) {
                family = theme.family();
                rows.add(new Entry(family, null, true));
            }
            rows.add(new Entry(theme.name(), theme, false));
        }
        return List.copyOf(rows);
    }

    static boolean select(GlassTheme.Picker picker, double offset) {
        if (offset < 0 || offset >= HEIGHT) return false;
        Entry entry = ROWS.get((int) (offset / STEP));
        if (entry.heading) return false;
        picker.selected(entry.label);
        return true;
    }

    static void draw(GlassTheme.Picker picker, float x, float y, float width, float mx, float my, ControlMotion motion, float blend) {
        var look = DropdownAppearance.INSTANCE;
        ControlMotion.text(motion.label,picker.getSelected(),look.typeface(),x+8,y+11,5,look.ink(),blend);
        if (motion.expansion<=0) return;
        int index = 0;
        float top = y + 19;
        for (Entry entry : ROWS) {
            boolean active = !entry.heading && picker.isSelected(entry.label);
            boolean hover = mx >= x+7 && mx < x+width-7 && my >= top && my < top+STEP;
            if (!entry.heading) motion.choice(index,active,hover,x+7,top,width-14,STEP-1);
            index++;
            look.typeface().draw(entry.label, x+11, top+3, entry.heading ? 5 : 5.5f,
                    entry.heading ? look.accentColor() : look.ink());
            if (entry.theme != null) {
                var t = entry.theme;
                Render2D.gradientRect(x+width-31, top+2, 20, 7,
                        new int[]{t.accent(),t.secondary(),t.end(),t.start()}, 2);
            }
            top += STEP;
        }
    }
}
