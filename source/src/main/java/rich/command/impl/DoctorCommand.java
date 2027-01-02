package rich.command.impl;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Formatting;
import rich.command.Command;
import rich.command.CommandManager;

import java.util.List;

public class DoctorCommand extends Command {
    public DoctorCommand() {
        super("doctor", "Локальная диагностика клиента", "diag");
    }

    @Override
    public void execute(String label, String[] args) {
        if (args.length != 0) {
            logDirect("Используйте " + CommandManager.getInstance().getPrefix() + label + " без аргументов.", Formatting.RED);
            return;
        }
        Runtime runtime = Runtime.getRuntime();
        long allocated = runtime.totalMemory();
        long used = allocated - runtime.freeMemory();
        MinecraftClient client = MinecraftClient.getInstance();
        logDirect("§fMinecraft " + version("minecraft") + " §7· Клиент " + version("copyright"));
        logDirect("§fJava " + Runtime.version().version().stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(".")) + " §7· Fabric Loader " + version("fabricloader"));
        var loader = FabricLoader.getInstance();
        String api = loader.isModLoaded("fabric-api") ? "Fabric API " + version("fabric-api") : "Модульная установка";
        logDirect("§f" + api + " §7· Lifecycle " + version("fabric-lifecycle-events-v1"));
        if (version("fabricloader").matches("(?i).*-rc([.-]?[0-9]+)?"))
            logDirect("§eУстановлен релиз-кандидат Fabric Loader. Для диагностики сравни со стабильной версией.");
        logDirect("§fПамять JVM §7(МиБ) · занято " + (used >> 20) + ", выделено "
                + (allocated >> 20) + ", лимит " + (runtime.maxMemory() >> 20));
        logDirect("§fFPS §7" + (client == null ? "нет данных" : client.getCurrentFps()));
    }

    private static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString())
                .orElse("неизвестно");
    }

    @Override
    public List<String> getLongDesc() {
        return List.of(getShortDesc(),
                "> " + CommandManager.getInstance().getPrefix() + getName() + " — версии, память JVM и FPS",
                "Без аргументов. Данные отображаются только в локальном чате.");
    }
}
