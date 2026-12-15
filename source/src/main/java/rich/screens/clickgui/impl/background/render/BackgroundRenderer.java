package rich.screens.clickgui.impl.background.render;

import net.minecraft.client.gui.DrawContext;
import rich.Initialization;
import rich.screens.clickgui.ClickGuiLayout;
import rich.util.render.Render2D;

import java.awt.*;

public class BackgroundRenderer {

    public void render(DrawContext context, float bgX, float bgY, float alphaMultiplier) {
        float alpha = Math.max(0f, Math.min(1f, alphaMultiplier));
        float width = ClickGuiLayout.BG_WIDTH;
        float height = ClickGuiLayout.BG_HEIGHT;

        // A single backdrop capture keeps every panel over the same moving world.
        Initialization.getInstance().getManager().getRenderCore().getBlurPipeline()
                .drawGlass(bgX, bgY, width, height, 7f, new float[]{12, 12, 12, 12},
                        new Color(14, 19, 30, (int) (255 * alpha)).getRGB());

        int top = new Color(71, 92, 130, (int) (22 * alpha)).getRGB();
        int bottom = new Color(4, 7, 14, (int) (26 * alpha)).getRGB();
        Render2D.gradientRect(bgX, bgY, width, height, new int[]{top, top, bottom, bottom}, 12);
        Render2D.outline(bgX, bgY, width, height, 0.7f,
                new Color(158, 182, 220, (int) (72 * alpha)).getRGB(), 12);
        Render2D.outline(bgX + 1, bgY + 1, width - 2, height - 2, 0.4f,
                new Color(177, 201, 237, (int) (34 * alpha)).getRGB(), 11);
    }

    public void renderCategoryPanel(float bgX, float bgY, float bgHeight, float alphaMultiplier) {
        Render2D.rect(bgX + 7.5f, bgY + 7.5f, 80, bgHeight - 15,
                new Color(8, 9, 14, (int)(150 * alphaMultiplier)).getRGB(), 8);
        Render2D.outline(bgX + 7.5f, bgY + 7.5f, 80, bgHeight - 15, 0.5f,
                new Color(49, 59, 78, (int)(155 * alphaMultiplier)).getRGB(), 8);

        Render2D.rect(bgX + 87.5f, bgY + 7.5f, 0.5f, bgHeight - 15,
                new Color(20, 24, 36, (int) (180 * alphaMultiplier)).getRGB(), 0);
    }
}
