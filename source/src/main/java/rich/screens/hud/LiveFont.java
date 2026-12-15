package rich.screens.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import rich.Initialization;
import rich.util.render.UiPose;
import rich.util.render.font.Font;
import rich.util.render.font.FontAtlas;

/** Use a single renderer for an entire label so fitting, shaping and painting agree. */
final class LiveFont extends Font {
    private final DrawContext context;
    private final FontAtlas atlas;

    LiveFont(DrawContext context, Font primary) {
        super(primary.getName());
        this.context = context;
        atlas = Initialization.getInstance().getManager().getRenderCore().getFontRenderer().getFont(getName());
    }

    private boolean useGameFont(String text) {
        if (atlas == null) return true;
        for (int i=0; i<text.length();) {
            int cp = text.codePointAt(i);
            if (!atlas.hasGlyph(cp) || cp == '&') return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    private static float unit(float size) {
        return size / MinecraftClient.getInstance().textRenderer.fontHeight;
    }

    @Override public float getWidth(String text,float size) {
        if (!useGameFont(text)) return super.getWidth(text,size);
        return MinecraftClient.getInstance().textRenderer.getWidth(text)*unit(size);
    }

    @Override public void drawCentered(String text,float x,float y,float size,int color) {
        draw(text,x-getWidth(text,size)*.5f,y,size,color);
    }

    @Override public void draw(String text,float x,float y,float size,int color) {
        if (!useGameFont(text)) {
            super.draw(text,x,y,size,color);
            return;
        }
        var pose = UiPose.current();
        int ink = pose.color(HudStyle.themedText(color));
        if ((ink>>>24)<4) return;
        var client = MinecraftClient.getInstance();
        float units = 2f/client.getWindow().getScaleFactor();
        float scale = unit(size)*units*pose.scale();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            // Include nested poses (e.g. media slide) without applying the HUD scale twice.
            matrices.identity();
            matrices.translate(pose.x(x)*units,pose.y(y)*units);
            matrices.scale(scale,scale);
            context.drawText(client.textRenderer,text,0,0,ink,false);
        } finally {
            matrices.popMatrix();
        }
    }
}
