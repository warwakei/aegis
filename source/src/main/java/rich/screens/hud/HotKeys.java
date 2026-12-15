package rich.screens.hud;

import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;
import rich.Initialization;
import rich.client.draggables.AbstractHudElement;
import rich.modules.module.ModuleStructure;
import rich.util.animations.Direction;
import rich.util.render.Render2D;
import rich.util.render.shader.Scissor;
import rich.util.render.font.Fonts;
import rich.util.string.KeyHelper;
import rich.screens.clickgui.theme.ClickGuiPalette;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class HotKeys extends AbstractHudElement {

    private List<ModuleStructure> keysList = new ArrayList<>();
    private long lastKeyChange = 0;
    private String currentRandomKey = "NONE";

    private static final class Entry {
        float shown;
        String bind;
        final HudText label = new HudText();
    }
    private final java.util.LinkedHashMap<String,Entry> entries = new java.util.LinkedHashMap<>();
    private float animatedWidth = 80;
    private float animatedHeight = 23;
    private long lastUpdateTime = System.currentTimeMillis();

    private static final float ANIMATION_SPEED = 8.0f;

    public HotKeys() {
        super("HotKeys", 300, 40, 80, 23, true);
        stopAnimation();
    }

    @Override
    public boolean visible() {
        return !scaleAnimation.isFinished(Direction.BACKWARDS);
    }

    @Override
    public void tick() {
        if (Initialization.getInstance() == null ||
                Initialization.getInstance().getManager() == null ||
                Initialization.getInstance().getManager().getModuleProvider() == null) {
            return;
        }

        keysList = Initialization.getInstance().getManager().getModuleProvider().getModuleStructures().stream()
                .filter(module -> module.isState() && !module.getHideFromKeybinds().isValue()
                        && module.getKey() != GLFW.GLFW_KEY_UNKNOWN)
                .toList();

        boolean hasActiveKeys = !keysList.isEmpty();
        boolean inChat = isChat(mc.currentScreen);

        if (hasActiveKeys || inChat) {
            startAnimation();
        } else {
            stopAnimation();
        }

        if (!hasActiveKeys && inChat) {
            long currentTime = System.currentTimeMillis();
            if (currentTime - lastKeyChange >= 1000) {
                List<String> availableKeys = List.of("A", "B", "C", "D", "E");
                currentRandomKey = availableKeys.get(new Random().nextInt(availableKeys.size()));
                lastKeyChange = currentTime;
            }
        }
    }

    private float lerp(float current, float target, float deltaTime) {
        if (HudStyle.experimental()) return HudStyle.follow(current,target);
        float factor = (float) (1.0 - Math.pow(0.001, deltaTime * ANIMATION_SPEED));
        return current + (target - current) * factor;
    }

    @Override
    public void drawDraggable(DrawContext context, int alpha) {
        if (alpha <= 0) return;

        float alphaFactor = alpha / 255.0f;

        long currentTime = System.currentTimeMillis();
        float deltaTime = (currentTime - lastUpdateTime) / 1000.0f;
        lastUpdateTime = currentTime;

        deltaTime = Math.min(deltaTime, 0.1f);

        float x = getX();
        float y = getY();

        boolean hasActiveKeys = !keysList.isEmpty();
        boolean showExample = !hasActiveKeys && isChat(mc.currentScreen);

        java.util.Set<String> active = new java.util.HashSet<>();
        if (showExample) {
            active.add("Example Module");
            entries.computeIfAbsent("Example Module",k -> new Entry()).bind = "[" + currentRandomKey + "]";
        }
        for (ModuleStructure module: keysList) {
            active.add(module.getName());
            entries.computeIfAbsent(module.getName(),k -> new Entry()).bind = "[" + KeyHelper.getKeyName(module.getKey()) + "]";
        }
        float offset = 23;
        float targetWidth = 80;
        var it = entries.entrySet().iterator();
        while (it.hasNext()) {
            var item = it.next();
            Entry row = item.getValue();
            row.shown = HudStyle.follow(row.shown,active.contains(item.getKey())?1:0);
            if (row.shown<=0) { it.remove(); continue; }
            offset += 11*row.shown;
            targetWidth = Math.max(targetWidth,Fonts.BOLD.getWidth(item.getKey(),6)+Fonts.BOLD.getWidth(row.bind,6)+50);
        }

        float targetHeight = offset + 2;

        animatedWidth = lerp(animatedWidth, targetWidth, deltaTime);
        animatedHeight = lerp(animatedHeight, targetHeight, deltaTime);

        if (Math.abs(animatedWidth - targetWidth) < 0.3f) {
            animatedWidth = targetWidth;
        }
        if (Math.abs(animatedHeight - targetHeight) < 0.3f) {
            animatedHeight = targetHeight;
        }

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(animatedHeight));

        float contentHeight = animatedHeight;
        int bgAlpha = (int) (255 * alphaFactor);

        if (contentHeight > 0) {
            HudStyle.panel(x, y, getWidth(), contentHeight, 5f, alphaFactor, HudStyle.Variant.SOFT);
        }

        Scissor.enable(x, y, getWidth(), contentHeight,2);

        long activeModules = keysList.size();
        String moduleCountText = String.valueOf(activeModules);
        float countTextWidth = Fonts.BOLD.getWidth(moduleCountText, 6);
        float activeTextWidth = Fonts.BOLD.getWidth("Active:", 6);

        float badgeX = x + getWidth() - countTextWidth - activeTextWidth + 2;
        float badgeY = y + 5;
        HudStyle.inset(badgeX, badgeY, 14, 12, 3, alphaFactor, HudStyle.Variant.ACCENT);
        Fonts.HUD_ICONS.draw("g", badgeX + 2, badgeY + 1, 10, ClickGuiPalette.textMuted(alphaFactor));

        HudStyle.heading("Binds", x + 8, y + 6.5f, ClickGuiPalette.textPrimary(alphaFactor));

        float moduleOffset = 23;
        for (var item : entries.entrySet()) {
            Entry row = item.getValue();
            float bindWidth = Fonts.BOLD.getWidth(row.bind,6);
            float bindBoxX = x + getWidth() - bindWidth - 11.5f;
            float top = y + moduleOffset;
            float a = row.shown*alphaFactor;
            HudStyle.inset(bindBoxX,top-2,bindWidth+4,9,3,a);
            Render2D.rect(x+8,top-1,1,7,ClickGuiPalette.borderSubtle(a),1);
            Fonts.BOLD.draw(item.getKey(),x+13+4*(1-row.shown),top-1.5f,6,ClickGuiPalette.textPrimary(a));
            row.label.draw(Fonts.BOLD,row.bind,bindBoxX+2,top-1,6,ClickGuiPalette.textMuted(a));
            moduleOffset += 11*row.shown;
        }

        Scissor.disable();
    }
}
