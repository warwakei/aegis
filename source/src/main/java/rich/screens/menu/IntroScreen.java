package rich.screens.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import rich.command.SetOptions;
import rich.util.render.Render2D;

/** One intro per client launch, for the RT interface preset. */
public final class IntroScreen extends Screen {
    private static final Identifier VIDEO = Identifier.of("rich", "intro/playing");
    private static boolean offered;
    private static final long DURATION = 46_000_000_000L;
    private static final long FADE = 900_000_000L;
    private static final long HOLD = 1_000_000_000L;
    private static final long SKIP_FADE = 350_000_000L;
    private final IntroMedia media = new IntroMedia();
    private VideoTexture texture;
    private long started, heldSince, skipStarted, blackSince;
    private int displayed = -1;
    private boolean released;

    private IntroScreen() { super(Text.literal("Intro")); }

    public static boolean offer() {
        if (!SetOptions.rtInterface || !SetOptions.rtGui || offered) return false;
        offered = true;
        return true;
    }

    public static IntroScreen create() { return new IntroScreen(); }

    private static final class VideoTexture extends AbstractTexture {
        VideoTexture(NativeImage image) {
            var device = RenderSystem.getDevice();
            glTexture = device.createTexture(() -> "Aegis intro",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    TextureFormat.RGBA8, image.getWidth(), image.getHeight(), 1, 1);
            glTextureView = device.createTextureView(glTexture);
            sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
            upload(image);
        }

        void upload(NativeImage image) {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                    glTexture, image, 0, 0, 0, 0, image.getWidth(), image.getHeight(), 0, 0);
        }
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        if (client.getOverlay() != null && started == 0) return;
        if (media.failed()) { finish(); return; }
        if (started == 0 && media.peek() != null) {
            started = now;
            media.startAudio();
        }

        boolean enter = client != null && GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_ENTER) == GLFW.GLFW_PRESS;
        if (enter && started != 0) {
            if (heldSince == 0) heldSince = now;
            if (now - heldSince >= HOLD && skipStarted == 0) skipStarted = now;
        } else heldSince = 0;

        long elapsed = started == 0 ? 0 : now - started;
        float fade = Math.max(0f, Math.min(1f, (float) (elapsed - DURATION) / FADE));
        if (skipStarted != 0) fade = Math.max(fade, Math.min(1f, (float) (now - skipStarted) / SKIP_FADE));
        media.volume = .75f * (1f - fade);
        if (fade >= 1f) {
            if (blackSince == 0) blackSince = now;
            context.fill(0, 0, width, height, 0xFF000000);
            if (now - blackSince >= 180_000_000L) finish();
            return;
        }

        int target = (int) (elapsed * 30 / 1_000_000_000L);
        IntroMedia.Frame frame;
        while (media.peek() != null && media.peek().index() <= target && (frame = media.poll()) != null) {
            try (IntroMedia.Frame current = frame) {
                if (texture == null) {
                    texture = new VideoTexture(current.image());
                    client.getTextureManager().registerTexture(VIDEO, texture);
                } else texture.upload(current.image());
                displayed = current.index();
            }
        }
        Render2D.beginOverlay();
        try {
            int rw = Render2D.getFixedScaledWidth(), rh = Render2D.getFixedScaledHeight();
            Render2D.rect(0, 0, rw, rh, 0xFF000000, 0);
            if (texture != null && displayed >= 0) {
                // Preserve the source aspect ratio on ultrawide displays.
                float scale = Math.min(rw / 960f, rh / 540f);
                float w = 960f * scale, h = 540f * scale;
                Render2D.texture(VIDEO, (rw - w) / 2f, (rh - h) / 2f, w, h, 0xFFFFFFFF);
                if (displayed == 0 && target == 0 && elapsed == 0)
                    org.slf4j.LoggerFactory.getLogger(IntroScreen.class).info("Intro first frame drawn");
                if (fade > 0) Render2D.rect(0, 0, rw, rh, ((int) (fade * 255) << 24), 0);
            }
        } finally { Render2D.endOverlay(); }
        String hint = "Удерживайте Enter, чтобы пропустить";
        int x = width - textRenderer.getWidth(hint) - 12;
        int y = height - 19;
        context.drawText(textRenderer, hint, x, y, 0xFFDDDDDD, true);
        if (heldSince != 0) {
            float progress = Math.min(1f, (float) (now - heldSince) / HOLD);
            context.fill(x, y + 11, x + (int) (textRenderer.getWidth(hint) * progress), y + 13, 0xFFFFFFFF);
        }
    }

    private void finish() {
        if (client != null) client.setScreen(new MainMenuScreen());
    }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public void removed() {
        if (released) return;
        released = true;
        media.close();
        if (texture != null && client != null) {
            client.getTextureManager().destroyTexture(VIDEO);
            texture = null;
        }
    }
}
