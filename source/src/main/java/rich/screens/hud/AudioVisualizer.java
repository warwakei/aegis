package rich.screens.hud;

import net.minecraft.client.gui.DrawContext;
import rich.command.impl.VibeCommand;
import rich.modules.impl.render.Hud;
import rich.util.render.font.Fonts;
import rich.util.sounds.MusicSession;
import rich.util.sounds.SpectrumAnalyzer;

public final class AudioVisualizer extends LiveWidget {
    private final Meter meter = new Meter(SpectrumAnalyzer.BANDS);

    private final HudText nameLabel = new HudText(), timeLabel = new HudText();
    private final rich.util.animations.UiMotion.Tint tint = new rich.util.animations.UiMotion.Tint();
    private final float[] modes = new float[3];
    private MusicSession lastSong;

    public AudioVisualizer() {
        super("Visualizer", 10, -1, 145, 52, true);
    }

    @Override public boolean visible() {
        if (y < 0) y = Math.max(0,viewHeight()-83);
        return VibeCommand.session() != null || isChat(mc.currentScreen);
    }

    @Override public void drawDraggable(DrawContext context, int alpha) {
        var bold = new LiveFont(context,Fonts.BOLD);
        Hud hud = Hud.getInstance();
        MusicSession song = VibeCommand.session();
        if (!visible()) song = lastSong;
        else lastSong = song;
        width = 145;
        height = 52;
        clampPosition();
        float a = alpha/255f;
        HudStyle.panel(x,y,width,height,8,a);
        int color = tint.step(accent(hud,song),HudStyle.blend());
        String title = song == null ? "Visualizer" : song.title;
        String time = song == null ? "IDLE" : song.paused ? "PAUSED" : clock(song.seconds());
        nameLabel.draw(bold,fit(bold,title,width-47,6.6f),x+8,y+6,6.6f,fade(0xFFF9F9FF,a));
        timeLabel.right(time,x+width-8,y+6,6,fade(color,a));
        meter.update(song,hud.sensitivity.getValue(),hud.reducedMotion.isValue());
        int mode = switch (hud.spectrum.getSelected()) {
            case "Curve" -> 2;
            case "Mirror" -> 1;
            default -> 0;
        };
        for(int i=0;i<modes.length;i++) {
            modes[i] = HudStyle.follow(modes[i],mode==i?1:0);
            if (modes[i]>.002f) signal().draw(x+7,y+16,width-14,28,meter.values,color,secondary(hud),i,a*modes[i]);
        }
    }
}
