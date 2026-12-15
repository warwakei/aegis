package rich.util.render.shader;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import rich.client.splash.SplashScreenManager;

import java.util.*;
import java.util.concurrent.*;

/** Resource discovery and GPU calls stay on the render thread. Immutable source
 * snapshots are checked concurrently; old jobs cannot publish into a new reload. */
public final class PipelineWarmup {
    private static final Logger LOG = LoggerFactory.getLogger(PipelineWarmup.class);
    private static final Set<Identifier> failed = new HashSet<>();
    private record Stage(Identifier id, ShaderType type) {}
    private record Job(RenderPipeline pipeline, CompletableFuture<String> result) {}
    private final List<Job> jobs = new ArrayList<>();
    private int total;
    private boolean splash;

    public static boolean failed(Identifier id) { return failed.contains(id); }

    public void clear() {
        jobs.forEach(job -> job.result.cancel(false));
        jobs.clear();
        failed.clear();
    }

    public void start(Executor executor, boolean showProgress) {
        clear();
        splash = showProgress;
        var loader = MinecraftClient.getInstance().getShaderLoader();
        Map<Stage, CompletableFuture<ShaderPreflight>> checks = new HashMap<>();
        java.util.function.Function<Stage, CompletableFuture<ShaderPreflight>> check = stage -> checks.computeIfAbsent(stage, key -> {
            try {
                String source = loader.getSource(key.id, key.type);
                return CompletableFuture.supplyAsync(() -> ShaderPreflight.inspect(key.id.toString(), source), executor);
            } catch (RuntimeException error) {
                LOG.warn("Cannot inspect " + key.id, error);
                return CompletableFuture.completedFuture(ShaderPreflight.inspect(key.id.toString(), null));
            }
        });
        RenderPipelines.getAll().stream()
                .filter(p -> p.getLocation().getNamespace().equals("rich"))
                .sorted(Comparator.comparingInt(p -> priority(p.getLocation().getPath())))
                .forEach(p -> {
                    var v = check.apply(new Stage(p.getVertexShader(), ShaderType.VERTEX));
                    var f = check.apply(new Stage(p.getFragmentShader(), ShaderType.FRAGMENT));
                    jobs.add(new Job(p, v.thenCombine(f, ShaderPreflight::compare)));
                });
        total = jobs.size();
        ShaderCompilationTracker.beginTracking(total);
    }

    private static int priority(String path) {
        return switch (path) {
            case "pipeline/rect", "pipeline/msdf", "pipeline/outline" -> 0;
            case "pipeline/gui_glass", "pipeline/kawase_down", "pipeline/kawase_up" -> 1;
            default -> 2;
        };
    }

    public void pump() {
        if (jobs.isEmpty()) return;
        long deadline = System.nanoTime() + 2_000_000;
        int compiled = 0;
        for (Iterator<Job> it = jobs.iterator(); it.hasNext();) {
            Job job = it.next();
            if (!job.result.isDone()) continue;
            it.remove();
            var p = job.pipeline;
            var id = p.getLocation();
            ShaderCompilationTracker.startCompilation(id.toString());
            long start = System.nanoTime();
            try {
                String warnings = job.result.join();
                if (!warnings.isEmpty()) LOG.warn("Shader preflight {}: {}", id, warnings);
                // Only the driver decides validity (includes may supply main).
                if (!RenderSystem.getDevice().precompilePipeline(p).isValid()) {
                    failed.add(id);
                    LOG.error("Invalid pipeline {} ({} / {})", id, p.getVertexShader(), p.getFragmentShader());
                }
            } catch (RuntimeException error) {
                failed.add(id);
                LOG.error("Could not compile " + id, error);
            } finally {
                ShaderCompilationTracker.completeShader();
                LOG.debug("{} compiled in {} us", id, (System.nanoTime() - start) / 1000);
            }
            if (splash && MinecraftClient.getInstance().getOverlay() instanceof net.minecraft.client.gui.screen.SplashOverlay)
                SplashScreenManager.updateProgress(20 + 35 * (total - jobs.size()) / total, "Шейдеры: " + id);
            if (++compiled == 3 || System.nanoTime() >= deadline) break;
        }
        if (jobs.isEmpty()) LOG.info("Shader warmup: {} pipelines, {} failed, {} ms GPU preparation", total,
                failed.size(), ShaderCompilationTracker.getShaderCompilationTime());
    }
}
