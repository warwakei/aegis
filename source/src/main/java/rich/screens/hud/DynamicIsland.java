package rich.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import rich.command.impl.VibeCommand;
import rich.modules.impl.render.Hud;
import rich.util.render.Render2D;
import rich.util.render.font.Fonts;
import rich.util.sounds.MusicSession;
import rich.util.sounds.TrackInfo;
import rich.util.sounds.WindowsMedia;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class DynamicIsland extends LiveWidget {
    private static final Identifier ART = Identifier.of("rich","dynamic/playing");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final int TEXT = 0xFFF9F9FF;
    private static final int QUIET = 0xC0C9C9D8;
    private static final int SMALL = 21, LARGE = 76;
    private static volatile Alert recent;
    private record Alert(String label, long until) {}
    private final Meter meter = new Meter(8);
    private final IslandMotion horizontal = new IslandMotion(116);
    private final IslandMotion vertical = new IslandMotion(SMALL);
    private TrackInfo.Cover uploaded;
    private MusicSession lastSong, external;
    private WindowsMedia.Track previousMedia;

    private MusicSession chooseTrack(Hud hud) {
        MusicSession game = VibeCommand.session();
        if (!hud.systemMedia.isValue() || game != null && game.manual) return game;
        var track = WindowsMedia.current();
        if (track == null || track.paused() && game != null) {
            external = null;
            previousMedia = null;
            return game;
        }
        if (!track.sameSong(previousMedia)) {
            external = new MusicSession(Identifier.of("rich","windows_media"),track.title(),false);
            external.title = track.title();
            external.artist = track.artist().isBlank() ? "Windows" : track.artist();
        }
        previousMedia = track;
        external.paused = track.paused();
        external.duration = track.duration();
        return external;
    }
    private long expandedUntil, frame;
    private boolean pinned, controls;
    private final rich.util.animations.UiMotion.Tint tint = new rich.util.animations.UiMotion.Tint();
    private final HudText clockLabel = new HudText(), trackLabel = new HudText(), artistLabel = new HudText();
    private final HudText elapsedLabel = new HudText(), lengthLabel = new HudText(), alertLabel = new HudText();
    private final float[] hotButtons = new float[3], hit = new float[3];
    private float hoverGlow, paused, media, coverIn, position = Float.NaN, progress;
    private String content;
    private boolean hadCover;
    private float radius;

    public DynamicIsland() {
        super("Dynamic Island",0,7,116,SMALL,false);
    }

    public static boolean alert(String label, long duration) {
        Hud hud = Hud.getInstance();
        if (hud == null || !hud.isState() || !hud.widgets.isSelected("Dynamic Island")
                || !hud.islandAlerts.isValue() || label.contains("Hi I'm a notification")) return false;
        recent = new Alert(label, System.nanoTime()+Math.clamp(duration,900,4500)*1_000_000L);
        return true;
    }

    @Override public float getRoundingRadius() { return radius; }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (mx<x || mx>x+width || my<y || my>y+height || button != 0) return false;
        if (recent != null && recent.until > System.nanoTime()) {
            recent = null;
            return true;
        }
        double center = mx - x - width*.5;
        if (controls && my >= y+50 && Math.abs(center) < 39) {
            hit[Math.abs(center)<13?1:center<0?0:2]=1;
            if (Math.abs(center)<13) VibeCommand.togglePause();
            else VibeCommand.skip(center<0 ? -1 : 1);
            return true;
        }
        pinned = !(pinned || expandedUntil > System.nanoTime());
        expandedUntil = 0;
        return true;
    }

    @Override public void drawDraggable(DrawContext context, int alpha) {
        HudStyle.darkCapsule(true);
        try { drawPlayer(context,alpha); }
        finally { HudStyle.darkCapsule(false); }
    }

    private void drawPlayer(DrawContext context,int alpha) {
        var bold = new LiveFont(context,Fonts.BOLD);
        var regular = new LiveFont(context,Fonts.REGULARNEW);
        Hud hud = Hud.getInstance();
        long now = System.nanoTime();
        double dt = (now-frame)*1e-9;
        frame = now;
        MusicSession song = chooseTrack(hud);
        if (song != lastSong) {
            pinned = false;
            progress = 0;
            expandedUntil = song == null || song.manual || song == external ? 0 : now + hud.islandHold.getInt()*1_000_000_000L;
            lastSong = song;
        }
        Alert alert = recent;
        if (alert != null && (alert.until <= now || !hud.islandAlerts.isValue())) alert = null;
        boolean expanded = alert == null && (pinned || expandedUntil > now);
        boolean reduce = hud.reducedMotion.isValue();
        if (hud.experimental()) dt *= hud.motionSpeed.getValue()/100f;
        String nextContent = alert != null ? "alert" : song == null ? "idle" : "music";
        if (!nextContent.equals(content)) { content = nextContent; media = 0; }
        media = HudStyle.follow(media,1);
        paused = HudStyle.follow(paused,song!=null && song.paused?1:0);
        int max = Math.max(50,viewWidth()-8);
        String title = song == null ? "" : song.title;
        float desiredWidth = alert != null ? Math.clamp(bold.getWidth(alert.label,7)+42,114,221)
                : expanded ? 192 : song == null ? 119 : Math.clamp(bold.getWidth(title,6.6f)+66,110,162);
        int desiredHeight = alert != null ? 29 : !expanded ? SMALL : song == null ? 42 : song.manual ? LARGE : 55;
        width = Math.min(max,Math.round(horizontal.advance(Math.min(max,desiredWidth),dt,reduce)));
        height = Math.max(18,Math.round(vertical.advance(desiredHeight,dt,reduce)));
        x = (viewWidth()-width)/2;
        position = HudStyle.follow(position,hud.islandTop.getInt());
        y = Math.min(Math.round(position),Math.max(0,viewHeight()-height));
        float a = alpha/255f;
        float expansion = Math.clamp((height-SMALL)/(float)(LARGE-SMALL),0,1);
        radius = Math.min(height*.5f,10.5f+6*expansion);
        boolean hover = isChat(mc.currentScreen) && over(x,y,width,height);
        hoverGlow = HudStyle.follow(hoverGlow,hover?1:0);
        int color = tint.step(accent(hud,song),HudStyle.blend());
        int end = secondary(hud);
        meter.update(song,1,reduce);
        float pulse = reduce || song == null ? 0 : (meter.values[0]+meter.values[1])*.5f;
        HudStyle.capsule(x,y,width,height,radius,a,expansion);
        // A quiet black core preserves contrast over snow and pale glass themes.
        Render2D.rect(x+.6f,y+.6f,width-1.2f,height-1.2f,fade(0xFF080810,a*(.63f-.11f*hoverGlow)),radius-.6f);
        int c1 = fade(color,a*(.09f+.13f*pulse));
        Render2D.gradientRect(x+1,y+1,width-2,height-2,new int[]{c1,0,fade(end,.09f*a),0},radius-1);
        Render2D.outline(x+.5f,y+.5f,width-1,height-1,.55f,fade(color,a*(.25f+.2f*pulse+.3f*hoverGlow)),radius-.5f);
        controls = false;
        try (var layer = new rich.util.render.UiPose(1,0,3*(1-media),media).push()) {
            if (alert != null) {
                float cy = y+height*.5f;
                Render2D.rect(x+8,cy-5,10,10,fade(color,.24f*a),5);
                Render2D.rect(x+11,cy-2,4,4,fade(color,a),2);
                alertLabel.draw(bold,fit(bold,alert.label,width-35,7),x+23,cy-3.5f,7,fade(TEXT,a));
                return;
            }
            if (song == null) {
                if (uploaded != null) { mc.getTextureManager().destroyTexture(ART); uploaded = null; }
                float cy = y+Math.min(height,23)*.5f;
                Render2D.rect(x+9,cy-2,4,4,fade(color,a),2);
                Fonts.JOSEFIN.draw("Aegis",x+17,cy-5,9,fade(TEXT,a));
                clockLabel.right(mc.getCurrentFps()+" FPS   "+LocalTime.now().format(CLOCK),x+width-10,cy-3,6,fade(TEXT,a));
                if (height>=34) regular.drawCentered("Music   /   vibe <track>",x+width*.5f,y+25,6,fade(QUIET,a*Math.clamp((height-34)/8f,0,1)));
                return;
            }
            float detail = Math.clamp((height-23)/17f,0,1);
            float size = 14 + 14*detail;
            float artX = x+4+5*detail, artY = y+3.5f+4.5f*detail;
            if (song.cover!=uploaded && song.cover!=null || song.cover==null && hadCover) coverIn=0;
            hadCover = song.cover!=null;
            coverIn = HudStyle.follow(coverIn,1);
            float inset = (1-coverIn)*size*.12f;
            drawArtwork(song.cover,artX+inset,artY+inset,size-2*inset,a*coverIn,color,end);
            float tx = artX+size+5, ty = y+7+3*detail;
            float available = Math.max(0,x+width-39-tx);
            float font = 6.6f+1.15f*detail;
            trackLabel.draw(bold,fit(bold,title,available,font),tx,ty,font,fade(TEXT,a));
            if (detail>.05f)
                artistLabel.draw(regular,fit(regular,song.artist,available,6.2f),tx,ty+11,6.2f,fade(QUIET,a*detail));
            float meterY = y+5+7*detail;
            if (paused>0) right("II",x+width-13,meterY+2,7,fade(color,a*paused));
            if (song == external && paused<1) {
                int ink = fade(color,a*(1-paused));
                for (int i=0;i<6;i++) Render2D.rect(x+width-21+i,meterY+2+i*.6f,1.1f,8-i*1.2f,ink,.5f);
            } else if (paused<1) signal().draw(x+width-32,meterY,22,11+5*detail,meter.values,color,end,1,a*(1-paused));
            if (height < 48) return;
            float fade = Math.clamp((height-47)/7f,0,1)*a;
            double time = song == external ? previousMedia.seconds(now) : song.seconds(), duration = song.duration;
            float rail = width-76;
            elapsedLabel.draw(regular,clock(time),x+11,y+41,5.7f,fade(QUIET,fade));
            lengthLabel.right(duration>0 ? clock(duration) : "--:--",x+width-11,y+41,5.7f,fade(QUIET,fade));
            if (rail > 0) {
                Render2D.rect(x+38,y+43,rail,2,fade(0x44FFFFFF,fade),1);
                if (duration>0) {
                    progress = HudStyle.follow(progress,(float)Math.clamp(time/duration,0,1));
                    float fill = rail*progress;
                    if (fill>0) Render2D.rect(x+38,y+43,fill,2,fade(color,fade),1);
                    Render2D.rect(x+36+fill,y+42,4,4,fade(TEXT,fade),2);
                }
            }
            if (height < 64 || !song.manual) return;
            controls = height>=71;
            float cx = x+width*.5f;
            for (int i=-1; i<=1; i++) {
                float px = cx+26*i;
                boolean hot = hover && over(px-12,y+50,24,22);
                float glow = hotButtons[i+1] = HudStyle.follow(hotButtons[i+1],hot?1:0);
                hit[i+1] = HudStyle.follow(hit[i+1],0);
                float reveal = Math.clamp((height-64)/12f,0,1);
                float zoom = .8f+.2f*reveal + .09f*glow - .20f*hit[i+1];
                try (var button = rich.util.render.UiPose.around(px,y+61,zoom,0,-5*(1-reveal),reveal).push()) {
                    Render2D.rect(px-9,y+52,18,18,fade(color,a*(.26f*glow+(i==0?.23f:.08f))),9);
                    if (i==0 && paused<1) {
                        Render2D.rect(px-3,y+57.5f,2,7,fade(TEXT,a*(1-paused)),.75f);
                        Render2D.rect(px+1,y+57.5f,2,7,fade(TEXT,a*(1-paused)),.75f);
                    }
                    if (i!=0 || paused>0) {
                        int dir = i == 0 ? 1 : i;
                        for (int j=0; j<6; j++) Render2D.rect(px+dir*(j-2.5f)-.6f,y+57.5f+j*.52f,
                                1.2f,7-j*1.04f,fade(TEXT,i==0?a*paused:a),.25f);
                        if (i!=0) Render2D.rect(px+dir*4-.7f,y+57.5f,1.4f,7,fade(TEXT,a),.5f);
                    }
                }
            }
        }
    }

    private boolean over(float left,float top,float w,float h) {
        var win = mc.getWindow();
        double mx = mc.mouse.getScaledX(win)*win.getScaleFactor()*.5;
        double my = mc.mouse.getScaledY(win)*win.getScaleFactor()*.5;
        var pose = rich.util.render.UiPose.current();
        mx = pose.localX(mx);
        my = pose.localY(my);
        return mx>=left && mx<=left+w && my>=top && my<=top+h;
    }

    private void drawArtwork(TrackInfo.Cover cover,float left,float top,float size,float a,int color,int end) {
        if (cover != null) {
            if (cover != uploaded) {
                NativeImage image = new NativeImage(64,64,false);
                for (int i=0;i<4096;i++) image.setColorArgb(i%64,i/64,cover.pixels()[i]);
                var texture = new NativeImageBackedTexture(() -> "Aegis album",image);
                mc.getTextureManager().registerTexture(ART,texture);
                uploaded = cover;
            }
            Render2D.texture(ART,left,top,size,size,1f,size*.28f,fade(0xFFFFFFFF,a));
        } else {
            Render2D.gradientRect(left,top,size,size,new int[]{fade(color,a),fade(end,a),
                    fade(0xFF211431,a),fade(color,a)},size*.5f);
            Render2D.rect(left+size*.22f,top+size*.22f,size*.56f,size*.56f,fade(0xCC0D0915,a),size*.28f);
            Render2D.rect(left+size*.42f,top+size*.42f,size*.16f,size*.16f,fade(TEXT,a),size*.08f);
        }
    }
}
