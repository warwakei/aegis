import java.nio.file.*;
import java.util.*;
import java.lang.reflect.Proxy;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.discovery.*;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.launch.*;
import net.fabricmc.loader.impl.metadata.*;

// Only the game and launcher environment are simulated. Fabric reads the real
// remapped client, Fabric API and all nested dependencies in a fresh JVM.
public class FabricProbe {
    static <T> T environment(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
            (proxy, method, args) -> {
                if (!values.containsKey(method.getName())) throw new UnsupportedOperationException(method.toString());
                return values.get(method.getName());
            }));
    }
    public static void main(String[] args) throws Exception {
        Path loader = Path.of(args[0]), api = Path.of(args[1]), client = Path.of(args[2]);
        Path dir = Path.of("").toAbsolutePath();
        FabricLauncherBase.setLauncher(environment(FabricLauncher.class, Map.of(
            "getEnvironmentType", EnvType.CLIENT, "isDevelopment", false)));
        var minecraft = new GameProvider.BuiltinMod(List.of(dir),
            new BuiltinModMetadata.Builder("minecraft", args[3]).build());
        var fabric = FabricLoaderImpl.INSTANCE;
        fabric.setGameProvider(environment(GameProvider.class, Map.of(
            "getArguments", new net.fabricmc.loader.impl.util.Arguments(), "getLaunchDirectory",dir,"getBuiltinMods",List.of(minecraft))));
        var discovery = new ModDiscoverer(new VersionOverrides(),new DependencyOverrides(dir));
        System.setProperty("fabric.addMods", String.join(java.io.File.pathSeparator, loader.toAbsolutePath().toString(), api.toAbsolutePath().toString(), client.toAbsolutePath().toString()));
        discovery.addCandidateFinder(new ArgumentModCandidateFinder(false));
        Map<String,Set<ModCandidateImpl>> disabled = new HashMap<>();
        var found = discovery.discoverMods(fabric,disabled);
        var resolved = ModResolver.resolve(found,EnvType.CLIENT,disabled);
        var versions = new TreeMap<String,String>();
        for (var mod : resolved) versions.put(mod.getId(),mod.getVersion().getFriendlyString());
        for (var expected : Map.of("minecraft",args[3],"fabricloader",args[4],
                "fabric-api",args[5],"copyright",args[6]).entrySet()) {
            if (!expected.getValue().equals(versions.get(expected.getKey())))
                throw new AssertionError("Expected "+expected+" in "+versions);
        }
        for (var id : List.of("fabric-lifecycle-events-v1","fabric-resource-loader-v1"))
            if (!versions.containsKey(id)) throw new AssertionError("Missing module " + id);
        // Verify both entrypoint interfaces against the Loader being tested.
        try (var classes = new java.net.URLClassLoader(new java.net.URL[]{client.toUri().toURL()},
                FabricProbe.class.getClassLoader())) {
            classes.loadClass("rich.Initialization").asSubclass(net.fabricmc.api.ClientModInitializer.class);
            classes.loadClass("rich.util.mods.config.wave.WaveCapesConfigOverride")
                .asSubclass(net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint.class);
        }
        System.out.println("Fabric Loader "+args[4]+" resolved "+versions.size()+" mods including Aegis "+args[6]+" on Minecraft "+args[3]);
    }
}
