package rich.screens.menu;

import rich.Initialization;
import rich.command.SetOptions;
import rich.screens.dropdown.DropdownAppearance;
import rich.util.render.GlassAppearance;
import rich.util.render.Render2D;
import rich.util.render.RtGlass;
import rich.util.render.UiPose;
import rich.util.render.font.Fonts;
import rich.util.render.pipeline.BlurPipeline;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared background and single pre-UI capture for the two RT menu views. Render thread only. */
public final class PrismMenu {
    private static final GlassAppearance LOOK = new GlassAppearance();
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM",Locale.ENGLISH);
    private static final String[] LABELS = {"Worlds","Servers","Profiles","Settings","Quit"};
    private static BlurPipeline glass;
    private static long epoch = -1, previous;
    private static float pointerX, pointerY, focusX = .5f, focusY = .5f;
    private static int accent;
    static {
        LOOK.tint.setValue(.42f);
        LOOK.shine.setValue(1.3f);
    }
    private PrismMenu() {}

    public static boolean active() { return SetOptions.rtGui && RtGlass.profile() != null; }
    public static int accent() { return accent; }

    static UiPose layout(int w,int h) {
        return UiPose.around(w*.5f,h*.5f,Math.min(1f,Math.min(Math.max(1,w)/440f,Math.max(1,h)/245f)),0,0,1);
    }

    private static int ink(int color,float alpha) {
        return (color & 0xFFFFFF) | Math.round(255*Math.clamp(alpha,0f,1f)) << 24;
    }

    public static void begin(int w,int h,float mx,float my,long now) {
        var core = Initialization.getInstance().getManager().getRenderCore();
        if (epoch < 0) epoch = now;
        float dt = Math.clamp(now - previous,0,100) * .001f;
        previous = now;
        float follow = 1f-(float)Math.exp(-dt*5);
        focusX += (Math.clamp(mx/Math.max(1,w),0,1)-focusX)*follow;
        focusY += (Math.clamp(my/Math.max(1,h),0,1)-focusY)*follow;
        pointerX = mx;
        pointerY = my;
        int primary = DropdownAppearance.menuAccent(), secondary = DropdownAppearance.menuSecondary();
        accent = 0xff000000 | (((primary & 0xfefefe) >>> 1) + 0x72787f);
        if (!core.sky().draw((now-epoch)*.001f,focusX,focusY,primary,secondary)) {
            Render2D.gradientRect(0,0,w,h,new int[]{0xff10132a,0xff15263e,0xff090d1d,0xff150f27},0);
        }
        glass = core.getBlurPipeline();
        if (!glass.captureBackdrop(core.getKawaseBlurPipeline(),2,.75f)) glass = null;
    }

    public static void panel(float x,float y,float w,float h,float radius,float alpha) {
        if (alpha <= .001f) return;
        Render2D.rect(x,y+2,w,h,ink(0x040615,.34f*alpha),radius);
        if (glass != null) {
            var pose = UiPose.current();
            LOOK.pointer((float)pose.localX(pointerX)-x,(float)pose.localY(pointerY)-y,.72f);
            glass.drawBackdropGlass(x,y,w,h,radius,4f,0xdd0a0b1d,alpha,LOOK);
        }
        float opacity = (glass == null ? .93f : .63f)*alpha;
        Render2D.gradientRect(x,y,w,h,new int[]{ink(0x242743,opacity),ink(0x10152e,opacity),
                ink(0x040819,opacity),ink(0x0d1026,opacity)},radius);
        Render2D.outline(x,y,w,h,.58f,ink(accent,.48f*alpha),radius);
    }

    static void home(int w,int h,float progress,float alpha,float hint,float pulse,String[] icons,float[] hover) {
        float cx = w*.5f, cy = h*.5f;
        float clockY = cy - Math.min(52,h*.054f) - progress*15 - (1-alpha)*14;
        LocalDateTime time = LocalDateTime.now();
        Fonts.JOSEFIN.drawCentered("A E G I S   /   N E O",cx,clockY-34,8,ink(accent,alpha));
        Fonts.REGULARNEW.drawCentered(CLOCK.format(time),cx,clockY-22,39,ink(0xf8faff,alpha));
        Fonts.REGULARNEW.drawCentered(DATE.format(time),cx,clockY+22,8,ink(0xe4eeff,alpha*.95f));
        if (hint > .01f) {
            float y = cy+Math.clamp(h*.2f,45,86)+(1-hint)*9;
            panel(cx-62,y,124,22,11,hint*alpha);
            Fonts.BOLD.drawCentered("Press any key to enter",cx,y+6.6f,7.8f,
                    ink(0xffffff,hint*alpha*(.87f+.13f*(float)Math.sin(pulse))));
        }
        if (progress <= .01f) return;
        float y = cy+52+(1-progress)*60;
        for (int i=0;i<icons.length;i++) {
            float x = cx+(i-2)*62;
            float a = alpha * Math.clamp((progress-.06f*Math.abs(i-2))*1.15f,0,1);
            float hot = hover[i];
            int tint = i==4 ? 0xffff869e : accent;
            float r = 18+4*progress+hot*2;
            panel(x-r,y-r,r*2,r*2,r,a);
            if (hot > .005f) {
                Render2D.rect(x-r,y-r,2*r,2*r,ink(tint,a*hot*.22f),r);
                Render2D.outline(x-r,y-r,2*r,2*r,1f,ink(tint,a*hot),r);
            }
            float size = 17 + hot*2;
            Fonts.MAINMENUSCREEN.drawCentered(icons[i],x+.5f,y-Fonts.MAINMENUSCREEN.getHeight(size)/2,
                    size,ink(hot>.6f ? tint : 0xffffff,a));
            Fonts.BOLD.drawCentered(LABELS[i],x,y+28,7.6f,ink(0x030417,a*.9f));
            Fonts.BOLD.drawCentered(LABELS[i],x,y+27,7.6f,ink(0xffffff,a*(.8f+.2f*hot)));
        }
    }
}
