package rich.screens.hud;

import net.minecraft.client.gui.DrawContext;
import rich.modules.impl.render.Hud;
import rich.util.render.FrameProfiler;
import rich.util.render.Render2D;
import rich.util.render.font.Fonts;

public final class PerformanceProfiler extends LiveWidget {
    private static final int TEXT = 0xFFF8F8FF;
    private static final int MUTED = 0xBBBDBDD1;

    private final float[] history = new float[48];
    private final float[] bars = new float[6];
    private final HudText[] labels = java.util.stream.Stream.generate(HudText::new).limit(21).toArray(HudText[]::new);
    private float displayHeight = Float.NaN;
    private String previousPage = "";
    private float page = 1;

    public PerformanceProfiler() {
        super("Performance Profiler", 10, 112, 149, 115, true);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (mx < x || mx > x+width || my < y || my > y+height) return false;
        if (button != 1 && (button != 0 || my < y+64 || my > y+77)) return false;
        var hud = Hud.getInstance();
        hud.profilePage.selected(nextPage(hud.profilePage.getSelected(), FrameProfiler.cpuSupported(),
                hud.gpuTiming.isValue() && FrameProfiler.gpuSupported()));
        return true;
    }

    static String nextPage(String page, boolean cpu, boolean gpu) {
        if (page.equals("Events") && cpu) return "CPU";
        if (!page.equals("Shaders") && gpu) return "Shaders";
        return "Events";
    }

    private static String decimal(double v) {
        long n = Math.round(v*100);
        return n/100 + "." + (n%100 < 10 ? "0" : "") + n%100;
    }

    @Override public void drawDraggable(DrawContext context, int alpha) {
        var bold = new LiveFont(context,Fonts.BOLD);
        var regular = new LiveFont(context,Fonts.REGULARNEW);
        Hud hud = Hud.getInstance();
        boolean gpu = hud.gpuTiming.isValue() && FrameProfiler.gpuSupported();
        boolean gpuPage = gpu && hud.profilePage.isSelected("Shaders");
        boolean cpuPage = FrameProfiler.cpuSupported() && hud.profilePage.isSelected("CPU");
        FrameProfiler.Sample s = FrameProfiler.sample(gpu,cpuPage);
        int rows = Math.clamp(hud.topRows.getInt(),1,6);
        width = 149;
        displayHeight = HudStyle.follow(displayHeight,82+10*rows);
        height = Math.round(displayHeight);
        for (int i=0;i<history.length;i++) history[i] = HudStyle.follow(history[i],s.graph()[i]);
        if (!previousPage.equals(hud.profilePage.getSelected())) {
            page = 0;
            previousPage = hud.profilePage.getSelected();
        }
        page = HudStyle.follow(page,1);
        clampPosition();
        float a = alpha/255f;
        int color = accent(hud,null);
        int ink = fade(TEXT,a), quiet = fade(MUTED,a), mark = fade(color,a);
        HudStyle.panel(x,y,width,height,8,a);
        HudStyle.heading("Performance",x+8,y+6,ink);
        labels[0].right(regular,mc.getCurrentFps()+" FPS",x+width-8,y+6,6.4f,mark);
        signal().draw(x+7,y+17,width-14,17,history,color,secondary(hud),3,a);
        labels[1].draw(regular,"P50 "+decimal(s.median())+"   P99 "+decimal(s.p99()),x+8,y+36,5.6f,ink);
        labels[2].right(regular,"max "+decimal(s.spike())+" ms",x+width-8,y+36,5.6f,s.spike() > 33 ? fade(0xFFFF926A,a) : quiet);
        String cpu = s.cpu() < 0 ? "-" : Math.round(s.cpu()*100)+"%";
        labels[3].draw(regular,"CPU "+cpu+"    Heap "+s.heap()+" MB",x+8,y+46,5.7f,ink);
        labels[4].right(regular,"GC "+s.gc()+" ms",x+width-8,y+46,5.7f,quiet);
        if (gpu) {
            double ms = FrameProfiler.gpuMillis();
            regular.draw("GPU render",x+8,y+55,5.7f,ink);
            labels[5].right(regular,ms < 0 ? "..." : decimal(ms)+" ms",x+width-8,y+55,5.7f,mark);
        } else regular.draw(hud.gpuTiming.isValue() ? "GPU unavailable" : "GPU timing off",x+8,y+55,5.7f,quiet);
        HudStyle.inset(x+5,y+64,width-10,12,4,a);
        labels[6].draw(bold,gpuPage ? "Shaders" : cpuPage ? "Module CPU" : "Module events",x+9,y+67,6,mark);
        labels[7].right(regular,gpuPage ? (FrameProfiler.truncated() ? "partial  ms/frame" : "ms/frame") : "ms/s",x+width-9,y+67,5.6f,quiet);
        var costs = gpuPage ? FrameProfiler.gpuCosts() : s.handlers();
        rich.util.render.shader.Scissor.enable(x,y+76,width,height-82,2f);
        try (var slide = new rich.util.render.UiPose(1,(1-page)*6,0,page).push()) {
            if (costs.isEmpty()) regular.draw("Waiting for samples",x+8,y+80,6,quiet);
            for (int i=0; i<Math.min(costs.size(),Math.min(6,(height-82)/10)); i++) {
                var c = costs.get(i);
                float top = y + 80 + i * 10;
                labels[8+i].draw(regular,fit(regular,c.name(),75,6),x+8,top,6,ink);
                float relative = (float)(c.ms() / Math.max(.00001,costs.getFirst().ms()));
                relative = bars[i] = HudStyle.follow(bars[i],relative);
                Render2D.rect(x+84,top+2,24,2,fade(color,.15f*a),1);
                if (relative>.01f) Render2D.rect(x+84,top+2,24*relative,2,mark,1);
                labels[14+i].right(regular,c.ms()<.01 ? "<0.01" : decimal(c.ms()),x+width-8,top,6,ink);
            }
        } finally { rich.util.render.shader.Scissor.disable(); }
    }
}
