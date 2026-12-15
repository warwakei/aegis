package rich.util.render.font;

import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class FontRenderer {

    private static final Logger LOGGER = LoggerFactory.getLogger("rich/FontRenderer");

    private final FontPipeline pipeline;
    private final Map<String, FontAtlas> fonts;
    private boolean initialized = false;

    public FontRenderer() {
        this.pipeline = new FontPipeline();
        this.fonts = new HashMap<>();
    }

    public void loadFont(String name, String path) {
        Identifier jsonId = Identifier.of("rich", "fonts/" + path + ".json");
        Identifier textureId = Identifier.of("rich", "fonts/" + path + ".png");
        FontAtlas atlas = new FontAtlas(jsonId, textureId);
        fonts.put(name, atlas);
        LOGGER.info("Registered font: {} -> {}", name, path);
    }

    public void loadAllFonts(Map<String, String> registry) {
        for (Map.Entry<String, String> entry : registry.entrySet()) {
            loadFont(entry.getKey(), entry.getValue());
        }
    }

    private final Map<String, CompletableFuture<FontAtlas>> pending = new HashMap<>();

    public void initialize() {
        if (!initialized) reload(java.util.concurrent.ForkJoinPool.commonPool());
    }

    public void reload(Executor executor) {
        pending.values().forEach(job -> job.cancel(false));
        pending.clear();
        var resources = net.minecraft.client.MinecraftClient.getInstance().getResourceManager();
        fonts.forEach((name, atlas) -> {
            var source = resources.getResource(atlas.metadata());
            if (source.isEmpty()) return;
            pending.put(name, CompletableFuture.supplyAsync(() -> atlas.reload(source), executor));
        });
        initialized = true;
    }

    /** Publish complete atlases at a frame boundary; retain old glyphs on bad reloads. */
    public void publishReady() {
        if (pending.isEmpty()) return;
        pending.entrySet().removeIf(entry -> {
            var job = entry.getValue();
            if (!job.isDone()) return false;
            if (!job.isCompletedExceptionally()) {
                FontAtlas next = job.getNow(null);
                if (next != null && next.getGlyphCount() > 0) fonts.put(entry.getKey(), next);
            } else LOGGER.warn("Atlas reload failed for {}", entry.getKey());
            return true;
        });
    }

    public boolean isInitialized() {
        return initialized;
    }

    public FontAtlas getFont(String name) {
        return fonts.get(name);
    }

    public void drawText(String fontName, String text, float x, float y, float size, int color) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, 0, 0, 0);
    }

    public void drawText(String fontName, String text, float x, float y, float size, int color, float rotation) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, 0, 0, rotation);
    }

    public void drawTextWithOutline(String fontName, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, outlineWidth, outlineColor, 0);
    }

    public void drawTextWithOutline(String fontName, String text, float x, float y, float size,
                                    int color, float outlineWidth, int outlineColor, float rotation) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        pipeline.drawText(atlas, text, x, y, size, color, outlineWidth, outlineColor, rotation);
    }

    public void drawCenteredText(String fontName, String text, float x, float y, float size, int color) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        float width = pipeline.getTextWidth(atlas, text, size);
        pipeline.drawText(atlas, text, x - width / 2, y, size, color, 0, 0, 0);
    }

    public void drawCenteredText(String fontName, String text, float x, float y, float size, int color, float rotation) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return;
        float width = pipeline.getTextWidth(atlas, text, size);
        float height = pipeline.getTextHeight(atlas, text, size);
        float centerX = x;
        float centerY = y + height / 2;
        pipeline.drawTextRotatedAroundPoint(atlas, text, x - width / 2, y, size, color, 0, 0, rotation, centerX, centerY);
    }

    public float getTextWidth(String fontName, String text, float size) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return 0;
        return pipeline.getTextWidth(atlas, text, size);
    }

    public float getLineHeight(String fontName, float size) {
        FontAtlas atlas = fonts.get(fontName);
        if (atlas == null) return size;
        atlas.ensureLoaded();
        return (atlas.getLineHeight() / atlas.getFontSize()) * size;
    }

    public void close() {
        pending.values().forEach(job -> job.cancel(false));
        pending.clear();
        pipeline.close();
        fonts.clear();
        initialized = false;
    }
}