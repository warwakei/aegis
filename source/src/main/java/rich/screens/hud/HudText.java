package rich.screens.hud;

import rich.util.animations.UiMotion;
import rich.util.render.font.Font;
import rich.util.render.font.Fonts;

/** Keep digits anchored while changing the value. Very frequent changes (e.g. flight
 * coordinates) replace the incoming text without restarting a fade every frame. */
final class HudText {
    private String previous, value;
    private float progress = 1;

    void right(String text, float x, float y, float size, int color) {
        draw(Fonts.REGULARNEW,text,x,y,size,color,true);
    }

    void right(Font font,String text,float x,float y,float size,int color) {
        draw(font,text,x,y,size,color,true);
    }

    void draw(Font font, String text, float x, float y, float size, int color) {
        draw(font,text,x,y,size,color,false);
    }

    private void draw(Font font, String text, float x, float y, float size, int color, boolean right) {
        if (!text.equals(value)) {
            if (progress>.75f && value!=null) {
                previous=value;
                progress=0;
            }
            value=text;
        }
        progress = HudStyle.follow(progress,1);
        if (progress>=1) previous=null;
        if (previous!=null) font.draw(previous,right?x-font.getWidth(previous,size):x,y-2*progress,size,
                LiveWidget.fade(color,1-progress));
        font.draw(text,right?x-font.getWidth(text,size):x,y+2*(1-progress),size,LiveWidget.fade(color,progress));
    }
}
