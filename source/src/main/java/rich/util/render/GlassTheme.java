package rich.util.render;

import rich.modules.module.setting.implement.SelectSetting;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Palette presets are read-only overlays. Custom HSBA values never get overwritten. */
public record GlassTheme(String name, String family, int panel, int start, int end, int accent, int secondary, int ink) {
    private static GlassTheme dark(String name, String family, int panel, int start, int end, int accent, int secondary) {
        return new GlassTheme(name, family, 0xEB000000 | panel, 0xFA000000 | start, 0xFA000000 | end,
                0xFF000000 | accent, 0xFF000000 | secondary, 0xFFF7F7FC);
    }

    private static final String DARK = "Dark", NEON = "Neon", CHILL = "Pastel / Chill", BRIGHT = "Vivid";
    public static final List<GlassTheme> ALL = List.of(
            dark("Crimson Moon", DARK, 0x090509, 0x721029, 0x260812, 0xFF3356, 0xA00026),
            dark("Obsidian", DARK, 0x18171E, 0x453850, 0x25232F, 0xB49AD8, 0x78658F),
            dark("Bloodline", DARK, 0x212125, 0x75242C, 0x38252A, 0xFF443E, 0xFA163B),
            dark("Abyss", DARK, 0x020A18, 0x06355A, 0x08112E, 0x44BFFF, 0x175DB8),
            dark("Shadow", DARK, 0x171719, 0x38383D, 0x252527, 0xCACACF, 0x848489),
            dark("Vampire", DARK, 0x160D14, 0x671438, 0x300F28, 0xF46998, 0xAC2252),
            dark("Onyx", DARK, 0x060607, 0x45474C, 0x18191C, 0xE2E6ED, 0x9FA5B0),
            dark("Aurora", NEON, 0x07172A, 0x096657, 0x502E8D, 0x46FFBD, 0x548BFF),
            dark("Cyberpunk", NEON, 0x101320, 0x575520, 0x005578, 0xFAFF16, 0x00EAFF),
            dark("Synthwave", NEON, 0x180C30, 0x93266E, 0x242B89, 0xFF65C8, 0x9951FF),
            dark("Toxic", NEON, 0x080D06, 0x3D5A06, 0x15311C, 0xB6FF00, 0x50FF18),
            dark("Hyperion", NEON, 0x0B0B28, 0x143B9A, 0x5618A3, 0x579FFF, 0xBB48FF),
            dark("Plasma", NEON, 0x180F27, 0x941657, 0x00608E, 0xFF4FAD, 0x22DFFF),
            dark("Matrix", NEON, 0x020B07, 0x005A2D, 0x092316, 0x20FF72, 0x00BB49),
            dark("Sakura", CHILL, 0x28232C, 0x81586F, 0x503847, 0xFFBED9, 0xFFF0F7),
            dark("Lavender", CHILL, 0x201E35, 0x645384, 0x34446D, 0xD5BBFF, 0x94AFF1),
            dark("Midnight", CHILL, 0x091329, 0x263E70, 0x162443, 0xE4F1FF, 0x96B7E8),
            dark("Nord", CHILL, 0x2E3440, 0x46576C, 0x3B4252, 0x88C0D0, 0x81A1C1),
            dark("Matcha", CHILL, 0x22281B, 0x56643D, 0x353925, 0xC6E29D, 0xFFF0C9),
            new GlassTheme("Cloud", CHILL, 0xFAF2F9FF, 0xFAC2E4FF, 0xFAFFFFFF, 0xFF1562A8, 0xFF6AC4FC, 0xFF102D4C),
            dark("Oceanic", CHILL, 0x031E2C, 0x056067, 0x0F385E, 0x50EBD6, 0x1B9DD7),
            dark("Sunset", BRIGHT, 0x211329, 0x994722, 0x582883, 0xFFA554, 0xC672FF),
            dark("Solaris", BRIGHT, 0x21150B, 0x815018, 0x452410, 0xFFD25E, 0xFF9C24),
            dark("Inferno", BRIGHT, 0x1B0E08, 0x9C3412, 0x703C07, 0xFF7626, 0xFFEA46),
            dark("Amethyst", BRIGHT, 0x190E2B, 0x672AAA, 0x37246E, 0xCB84FF, 0x8946FF),
            dark("Emerald", BRIGHT, 0x061812, 0x076041, 0x0D352D, 0x24F59B, 0x09BC83),
            dark("Frost", BRIGHT, 0x102234, 0x35668A, 0x314565, 0x9EEAFF, 0xFFFFFF)
    );
    private static final Map<String, GlassTheme> INDEX = ALL.stream().collect(Collectors.toUnmodifiableMap(GlassTheme::name, t -> t));

    public static final class Picker extends SelectSetting {
        public Picker() {
            super("Palette", "");
            value(java.util.stream.Stream.concat(java.util.stream.Stream.of("Custom"), ALL.stream().map(GlassTheme::name))
                    .toArray(String[]::new));
        }
        public GlassTheme theme() { return INDEX.get(getSelected()); }
        public boolean custom() { return theme() == null; }
    }
}
