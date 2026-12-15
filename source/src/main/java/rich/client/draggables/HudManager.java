package rich.client.draggables;

import net.minecraft.client.gui.DrawContext;
import rich.events.impl.PacketEvent;
import rich.modules.impl.render.Hud;
import rich.screens.hud.*;
import rich.util.config.impl.drag.DragConfig;

import java.util.ArrayList;
import java.util.List;

public class HudManager {

    private final List<HudElement> elements = new ArrayList<>();
    private final HudMotion motion = new HudMotion();
    private boolean initialized = false;

    public HudManager() {
    }

    public void initElements() {
        if (initialized) return;

        register(new Watermark());
        register(new WatermarkTps());
        register(new HotKeys());
        register(new Notifications());
        register(new test());
        register(new Potions());
        register(new CoolDowns());
        register(new TargetHud());
        register(new Coords());
        register(new Bps());
        register(new Info());
        register(new Staff());
        register(new Inventory());
        register(new PerformanceProfiler());
        register(new AudioVisualizer());
        register(new DynamicIsland());

        initialized = true;

        DragConfig.getInstance().load();
    }

    public void register(HudElement element) {
        elements.add(element);
    }

    public void onPacket(PacketEvent e) {
        for (HudElement element : elements) {
            element.onPacket(e);
        }
    }

    public void render(DrawContext context, float tickDelta, int mouseX, int mouseY) {
        Hud hud = Hud.getInstance();
        if (hud == null) return;
        if (!hud.experimental()) {
            motion.reset();
            if (hud.isState()) for (HudElement element : elements)
                if (isElementEnabled(element)) element.render(context,tickDelta);
            return;
        }
        var screen = net.minecraft.client.MinecraftClient.getInstance().currentScreen;
        boolean showing = hud.isState() && !(hud.hideOnDropdown.isValue()
                && screen instanceof rich.screens.dropdown.DropdownScreen);
        if (!motion.begin(hud,showing)) return;
        boolean chat = screen instanceof net.minecraft.client.gui.screen.ChatScreen;
        if (!chat) {
            mouseX = (int)Drag.coordinate(mouseX);
            mouseY = (int)Drag.coordinate(mouseY);
        }
        HudElement hovered = showing && chat ? getElementAt(mouseX,mouseY) : null;
        try {
            HudStyle.begin(hud);
            for (HudElement element : elements) {
                motion.render(element,showing && isElementEnabled(element),context,tickDelta,hovered==element,mouseX,mouseY,hud);
            }
        } finally {
            HudStyle.end();
        }
    }

    public void tick() {
        for (HudElement element : elements) {
            if (isElementEnabled(element)) {
                element.tick();
            }
        }
    }

    private boolean isElementEnabled(HudElement element) {
        Hud hud = Hud.getInstance();
        if (hud == null || !hud.isState()) return false;

        String name = element.getName();
        return hud.interfaceSettings.isSelected(name) || hud.widgets.isSelected(name);
    }

    public HudElement getElementAt(double mouseX, double mouseY) {
        for (int i = elements.size() - 1; i >= 0; i--) {
            HudElement element = elements.get(i);
            if (isElementEnabled(element) && (Hud.getInstance().experimental() ? HudMotion.wantsDisplay(element) : element.visible())) {
                var pose = motion.pose(element);
                double x = pose.localX(mouseX), y = pose.localY(mouseY);
                if (pose.opacity()>.08f && x>=element.getX() && x<=element.getX()+element.getWidth()
                        && y>=element.getY() && y<=element.getY()+element.getHeight()) {
                    return element;
                }
            }
        }
        return null;
    }

    rich.util.render.UiPose displayedPose(HudElement element) { return motion.pose(element); }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        HudElement hit = getElementAt(mouseX, mouseY);
        if (hit == null) return false;
        motion.press(hit);
        var pose = motion.pose(hit);
        return hit.mouseClicked(pose.localX(mouseX),pose.localY(mouseY),button);
    }

    public void saveConfig() {
        DragConfig.getInstance().save();
    }

    public void loadConfig() {
        DragConfig.getInstance().load();
    }

    public List<HudElement> getElements() {
        return elements;
    }

    public List<HudElement> getEnabledElements() {
        List<HudElement> enabled = new ArrayList<>();
        for (HudElement element : elements) {
            if (isElementEnabled(element)) {
                enabled.add(element);
            }
        }
        return enabled;
    }

    public boolean isInitialized() {
        return initialized;
    }
}
