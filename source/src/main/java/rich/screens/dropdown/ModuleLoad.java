package rich.screens.dropdown;

import rich.modules.module.ModuleStructure;

/** Relative estimates while enabled, not measured percentages. */
record ModuleLoad(int cpu, int gpu) {
    private static final ModuleLoad UNKNOWN = new ModuleLoad(-1, -1);

    static ModuleLoad estimate(ModuleStructure module) {
        return switch (module.getClass().getSimpleName()) {
            case "Aura" -> new ModuleLoad(3, 0);
            case "BlockESP", "BedESP", "WorldParticles" -> new ModuleLoad(2, 2);
            case "GlassHands" -> new ModuleLoad(1, 3);
            case "Esp", "Tracers", "TargetESP", "Particles", "Hud", "ItemPhysic" -> new ModuleLoad(1, 2);
            case "HitEffect", "Arrows", "JumpCircle", "BlockOverlay", "ChinaHat" -> new ModuleLoad(1, 1);
            case "SchematicPrinter", "AntiBot", "ProjectileHelper" -> new ModuleLoad(2, 0);
            case "AutoSprint", "AutoRespawn", "InventoryMove", "NoPush", "ClientSounds",
                 "AutoTool", "ItemScroller", "AutoTotem", "NameProtect", "JenroDonText" -> new ModuleLoad(1, 0);
            default -> UNKNOWN;
        };
    }

    String cpuLabel() { return label("C", cpu); }
    String gpuLabel() { return label("G", gpu); }

    private static String label(String prefix, int estimate) {
        return prefix + (estimate < 0 ? "-" : Integer.toString(estimate));
    }

    static int color(int estimate) {
        return switch (estimate) {
            case 3 -> 0xFFFFAB9E;
            case 2 -> 0xFFFFD596;
            case 1 -> 0xFFA8DFC5;
            default -> 0xFFADB0C4;
        };
    }
}
