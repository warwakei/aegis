package rich.screens.dropdown;

import rich.util.animations.UiMotion;
import rich.util.render.Render2D;
import rich.util.render.font.Font;
import java.util.ArrayList;
import static rich.util.animations.UiMotion.follow;

/** One instance per control. Tracks survive reversals and never depend on row index. */
final class ControlMotion {
    private static final DropdownAppearance LOOK = DropdownAppearance.INSTANCE;
    final UiMotion.Label label = new UiMotion.Label();
    final UiMotion.Tint tint = new UiMotion.Tint();
    private final float[] channels = {Float.NaN,Float.NaN,Float.NaN,Float.NaN};
    private final ArrayList<float[]> choices = new ArrayList<>();
    float presence, hover, focus, press, expansion, toggle = Float.NaN, clickX;
    boolean shown;
    private float blend;

    void step(boolean visible, boolean open, boolean focused, float step) {
        shown = visible;
        blend = step;
        presence = follow(presence,visible?1:0,blend);
        expansion = follow(expansion,open?1:0,blend);
        focus = follow(focus,focused?1:0,blend);
        press = follow(press,0,blend);
        if (!visible) hover = follow(hover,0,blend);
    }
    void click(float localX) {
        if (LOOK.animations.isValue()) press = 1;
        clickX = localX;
    }
    void paint(float x, float y, float w, float h, boolean over, int accent) {
        hover = follow(hover, over?1:0,blend);
        if (press <= .01f || w < 1 || h < 1) return;
        float size = Math.min(w, 6 + (w-6)*(1-press));
        float left = Math.clamp(x+clickX-size*.5f,x,x+w-size);
        Render2D.rect(left,y,size,h,DropdownAppearance.opacity(accent,press*.23f),Math.min(3,h*.5f));
    }
    float channel(int i,float value) {
        return channels[i] = follow(channels[i], value, 1-(1-blend)*(1-blend));
    }
    void choice(int i, boolean selected, boolean over, float x, float y, float w, float height) {
        while (choices.size()<=i) choices.add(new float[]{Float.NaN,0});
        float[] state = choices.get(i);
        state[0] = follow(state[0],selected?1:0,blend);
        state[1] = follow(state[1],over?1:0,blend);
        float fill = state[0]*.21f+state[1]*.13f;
        if (fill>.001f) Render2D.rect(x,y,w,height,DropdownAppearance.opacity(LOOK.accentColor(),fill),2);
        if (state[0]>.01f) {
            float h = (height-3)*state[0];
            Render2D.rect(x+1,y+(height-h)/2,1,h,DropdownAppearance.opacity(LOOK.accentColor(),state[0]),.5f);
        }
    }
    static void text(UiMotion.Label state, String text, Font font, float x, float y, float size, int color, float blend) {
        float t = state.step(text,blend);
        if (state.previous()!=null) font.draw(state.previous(),x,y-2*t,size,DropdownAppearance.opacity(color,1-t));
        font.draw(text,x,y+2*(1-t),size,DropdownAppearance.opacity(color,t));
    }
}
