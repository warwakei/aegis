package rich.client.draggables;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import rich.modules.impl.render.Hud;
import rich.screens.hud.DynamicIsland;
import rich.screens.hud.HudStyle;
import rich.util.animations.UiMotion;
import rich.util.render.Render2D;
import rich.util.render.UiPose;

import java.util.IdentityHashMap;
import static rich.util.animations.UiMotion.follow;

/** All transient positions stay out of DragConfig. Only the logical anchor is saved. */
final class HudMotion {
    private static final class State {
        float shown, hover, pressed, held, left = Float.NaN, top = Float.NaN;
        UiPose pose = UiPose.IDENTITY;
    }

    private final IdentityHashMap<HudElement,State> states = new IdentityHashMap<>();
    private float scale = Float.NaN;
    private long last;
    private float step, fast;
    private boolean reduced;

    boolean begin(Hud hud, boolean showing) {
        long now = System.nanoTime();
        reduced = hud.reducedMotion.isValue();
        double seconds = last==0 || now-last>500_000_000L ? 1.0/60 : (now-last)*1e-9;
        if (last!=0 && now-last>500_000_000L) states.clear();
        last = now;
        seconds *= hud.motionSpeed.getValue()/100f;
        step = reduced ? 1 : UiMotion.blend(seconds,.066);
        fast = reduced ? 1 : UiMotion.blend(seconds,.033);
        scale = follow(scale,hud.widgetScale.getValue()/100f,step);
        if (showing) return true;
        for (var state: states.values()) if (state.shown>0) return true;
        return false;
    }

    void reset() {
        states.clear();
        scale = Float.NaN;
        last = 0;
    }

    UiPose pose(HudElement element) {
        State state = states.get(element);
        return state == null ? UiPose.IDENTITY : state.pose;
    }

    void press(HudElement element) {
        var state = states.get(element);
        if (state != null && !reduced) state.pressed = 1;
    }

    static boolean wantsDisplay(HudElement element) {
        return element.visible() && (!(element instanceof AbstractHudElement widget)
                || widget.scaleAnimation.isDirection(rich.util.animations.Direction.FORWARDS));
    }

    void render(HudElement element, boolean enabled, DrawContext context, float tickDelta,
                boolean hover, int mx, int my, Hud hud) {
        boolean visible = enabled && wantsDisplay(element);
        State state = states.get(element);
        if (state == null) {
            if (!visible) return;
            states.put(element,state = new State());
        }
        state.shown = follow(state.shown,visible?1:0,step);
        if (state.shown<=0) { states.remove(element); return; }
        boolean held = Drag.dragging(element);
        boolean island = element instanceof DynamicIsland;
        state.hover = follow(state.hover,hover?1:0,step);
        state.pressed = follow(state.pressed,0,step);
        state.held = follow(state.held,held?1:0,step);
        float movement = held || island ? 1 : fast;
        state.left = follow(state.left,element.getX(),movement);
        state.top = follow(state.top,element.getY(),movement);
        // Initial placement of the visualizer / notifications is decided on first draw.
        if (element.getY()<0 || element instanceof rich.screens.hud.Notifications && element.getX()==0 && element.getY()==0) {
            state.top = Float.NaN;
            state.left = Float.NaN;
        }
        float dx = Float.isNaN(state.left)?0:state.left-element.getX();
        float dy = Float.isNaN(state.top) ? 0 : state.top-element.getY();
        float t = state.shown;
        float lift = reduced ? 0 : state.hover*.012f + state.held*.023f - state.pressed*.045f;
        float factor = scale*(1-.085f*(1-t)+lift);
        var win = MinecraftClient.getInstance().getWindow();
        float cx = island ? win.getFramebufferWidth()*.25f : element.getX();
        float cy = element.getY();
        if (!island) dx += element.getWidth()*(scale-factor)*.5f;
        dy += (island?-7:6)*(1-t) - (reduced?0:state.held*1.25f);
        UiPose pose = UiPose.around(cx,cy,factor,dx,dy,t);
        if (!island && !Float.isNaN(state.top)) {
            pose = pose.within(element.getX(),element.getY(),element.getWidth(),element.getHeight(),
                    win.getFramebufferWidth()*.5f,win.getFramebufferHeight()*.5f);
        }
        state.pose = pose;
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        float units = 2f / win.getScaleFactor();
        matrices.translate(pose.tx()*units,pose.ty()*units);
        matrices.scale(factor,factor);
        try (var ignored = pose.push()) {
            hud.glass.pointer((float)pose.localX(mx)-element.getX(),(float)pose.localY(my)-element.getY(),
                    reduced?0:state.hover*.6f);
            HudStyle.interaction(t-1+state.held*.35f+state.pressed*.4f);
            // The pose owns both directions of the fade. Do not multiply by
            // the classic fixed 300 ms timer, which would cut off slow exits.
            if (element instanceof AbstractHudElement widget) {
                widget.lastTickDelta = tickDelta;
                widget.drawDraggable(context,255);
            } else if (visible) {
                element.render(context,tickDelta);
            }
            if (state.hover>.005f || state.pressed>.005f || held) {
                float offset = 1+state.hover+state.held;
                int color = (hud.accentColor()&0xFFFFFF) |
                        (Math.round(255*Math.min(1,.46f*state.hover+.48f*state.pressed+.35f*state.held))<<24);
                Render2D.outline(element.getX()-offset,element.getY()-offset,element.getWidth()+offset*2,
                        element.getHeight()+offset*2,.55f+.4f*state.pressed,color,element.getRoundingRadius()+offset);
            }
        } finally {
            hud.glass.pointer(0,0,0);
            HudStyle.interaction(0);
            matrices.popMatrix();
        }
    }
}
