package rich.screens.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import rich.command.impl.VibeCommand;
import rich.modules.impl.render.Hud;
import rich.util.animations.UiMotion;
import rich.util.render.Render2D;
import rich.util.render.UiPose;
import rich.util.render.font.Fonts;
import rich.util.sounds.MusicSession;
import rich.util.sounds.TrackInfo;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;

public final class DynamicIsland extends LiveWidget {
    private static final Identifier ART = Identifier.of("rich","dynamic/playing");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final int TEXT = 0xFFF9F9FF, QUIET = 0xE2D6D6E4;
    private static final int SMALL = 22, LARGE = 82, IDLE = 123;
    private static volatile Alert recent;
    private record Alert(String label, long start, long until) {}
    private final Meter meter = new Meter(10);
    private final IslandMotion horizontal = new IslandMotion(IDLE);
    private final IslandMotion vertical = new IslandMotion(SMALL);
    private final IslandPlayback timeline = new IslandPlayback();
    private final IslandTicker titleTicker = new IslandTicker(), artistTicker = new IslandTicker();
    private final UiMotion.Tint tint = new UiMotion.Tint();
    private final HudText fpsLabel = new HudText(), clockLabel = new HudText();
    private final HudText elapsedLabel = new HudText(), lengthLabel = new HudText();
    private final float[] hotButtons = new float[3], hit = new float[3];
    private final float[] fpsSamples = new float[32], graph = new float[fpsSamples.length];
    private TrackInfo.Cover uploaded;
    private MusicSession lastSong, preserveOpen;
    private Alert displayedAlert;
    private long expandedUntil, frame, lastSample;
    private boolean pinned, controls, canToggleTime;
    private float hoverGlow, paused, media, coverIn, position = Float.NaN, radius;
    private float timeLeft, timeHover, miniProgress, pointerX, pointerY;
    private String wallClock;
    private long wallSecond = Long.MIN_VALUE;

    public DynamicIsland() {
        super("Dynamic Island",0,7,IDLE,SMALL,false);
    }

    public static boolean alert(String label, long duration) {
        Hud hud = Hud.getInstance();
        if (hud == null || !hud.isState() || !hud.widgets.isSelected("Dynamic Island")
                || !hud.islandAlerts.isValue() || label == null || label.isBlank()
                || label.contains("Hi I'm a notification")) return false;
        long now = System.nanoTime();
        recent = new Alert(label,now,now+Math.clamp(duration,900,4500)*1_000_000L);
        return true;
    }

    @Override public float getRoundingRadius() { return radius; }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (mx<x || mx>x+width || my<y || my>y+height || (button!=0 && button!=1)) return false;
        if (displayedAlert != null) {
            if (displayedAlert == recent) recent = null;
            return true;
        }
        // Never control another song when playback changed between render and click.
        boolean manual = lastSong != null && lastSong.manual && lastSong == VibeCommand.session();
        if (button == 1) {
            if (!manual) return false;
            VibeCommand.togglePause();
            hit[IslandPlayback.PLAY_PAUSE] = 1;
            return true;
        }
        if (canToggleTime && mx>=timeLeft && my>=y+38 && my<=y+51) {
            timeline.toggleRemaining();
            return true;
        }
        int target = IslandPlayback.button(mx-x-width*.5,my-y);
        if (controls && target != -1) {
            if (!manual) return true;
            hit[target] = 1;
            if (target == IslandPlayback.PLAY_PAUSE) VibeCommand.togglePause();
            else {
                VibeCommand.skip(target == IslandPlayback.PREVIOUS ? -1 : 1);
                var next = VibeCommand.session();
                if (next != null && next.manual && next != lastSong) preserveOpen = next;
            }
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
        double realDt = frame == 0 ? 1 : (now-frame)*1e-9;
        frame = now;
        double dt = realDt*HudStyle.speed();
        boolean reduce = hud.reducedMotion.isValue();
        MusicSession song = LiveMusic.current(hud);
        boolean changed = song != lastSong;
        if (changed) {
            // New .vibe commands start compact. The transport can cycle songs
            // without closing the player, as can an already expanded Windows playlist.
            pinned = song != null && (song == preserveOpen
                    || pinned && lastSong != null && !lastSong.manual && !song.manual);
            preserveOpen = null;
            expandedUntil = song == null || song.manual || LiveMusic.external(song)
                    ? 0 : now + hud.islandHold.getInt()*1_000_000_000L;
            lastSong = song;
            titleTicker.reset();
            artistTicker.reset();
            coverIn = miniProgress = timeHover = 0;
        }
        Alert alert = recent;
        if (alert != null && (alert.until <= now || !hud.islandAlerts.isValue())) {
            if (recent == alert) recent = null;
            alert = null;
        }
        if (alert != displayedAlert || changed && alert == null) media = 0;
        displayedAlert = alert;
        boolean expanded = alert == null && (pinned || expandedUntil > now);
        media = HudStyle.follow(media,1);
        paused = HudStyle.follow(paused,song!=null && song.paused ? 1 : 0);
        String title = song == null ? "" : clean(song.title,"Music");
        int max = Math.max(50,(int)((viewWidth()-8)/Math.max(1,UiPose.current().scale())));
        float desiredWidth = alert != null ? Math.clamp(bold.getWidth(alert.label,7)+42,114,221)
                : expanded ? song == null ? 180 : 204
                : song == null ? IDLE : Math.clamp(bold.getWidth(title,6.8f)+63,112,171);
        int desiredHeight = alert != null ? 29 : !expanded ? SMALL : song == null ? 47 : song.manual ? LARGE : 57;
        width = Math.min(max,Math.round(horizontal.advance(Math.min(max,desiredWidth),dt,reduce)));
        height = Math.max(19,Math.round(vertical.advance(desiredHeight,dt,reduce)));
        x = (viewWidth()-width)/2;
        position = HudStyle.follow(position,hud.islandTop.getInt());
        y = Math.min(Math.round(position),Math.max(0,viewHeight()-height));
        float a = alpha/255f;
        float expansion = Math.clamp((height-SMALL)/(float)(LARGE-SMALL),0,1);
        radius = Math.min(height*.5f,11+6*expansion);
        boolean hover = updatePointer();
        hoverGlow = HudStyle.follow(hoverGlow,hover ? 1 : 0);
        int color = tint.step(accent(hud,song),HudStyle.blend());
        int end = secondary(hud);
        meter.update(song,hud.sensitivity.getValue(),reduce);
        float pulse = reduce || song == null || song.paused ? 0 : (meter.values[0]+meter.values[1])*.5f;
        drawGlass(a,expansion,color,end,pulse);
        controls = canToggleTime = false;
        if (uploaded != null && (song == null || song.cover == null)) {
            mc.getTextureManager().destroyTexture(ART);
            uploaded = null;
            coverIn = 0;
        }
        sampleFps(now,mc.getCurrentFps());
        try (var layer = new UiPose(1,0,3*(1-media),media).push()) {
            if (alert != null) drawAlert(bold,alert,now,a,color,end);
            else if (song == null) drawIdle(regular,a,color,end);
            else {
                timeline.update(LiveMusic.seconds(song,now),song.duration);
                drawSong(hud,song,bold,regular,title,color,end,a,pulse,Math.clamp(realDt,0,.2),reduce);
            }
        }
    }

    private void drawGlass(float a, float expansion, int color, int end, float pulse) {
        HudStyle.capsule(x,y,width,height,radius,a,expansion);
        // Keep the content legible over snow, even with a light glass palette.
        Render2D.rect(x+.6f,y+.6f,width-1.2f,height-1.2f,fade(0xFF080810,a*(.70f-.08f*hoverGlow)),radius-.6f);
        int c1 = fade(color,a*(.11f+.13f*pulse));
        Render2D.gradientRect9(x+1,y+1,width-2,height-2,
                c1,fade(0x16FFFFFF,a),fade(end,a*.08f),
                fade(color,a*.06f),0,fade(end,a*.04f),
                0,0,fade(end,a*.10f),radius-1);
        Render2D.outline(x+.5f,y+.5f,width-1,height-1,.55f,
                fade(color,a*(.23f+.2f*pulse+.3f*hoverGlow)),radius-.5f);
    }

    private void drawAlert(LiveFont bold, Alert alert, long now, float a, int color, int end) {
        float cy = y+height*.5f;
        Render2D.rect(x+8,cy-5,10,10,fade(color,.24f*a),5);
        Render2D.rect(x+11,cy-2,4,4,fade(color,a),2);
        bold.draw(fit(bold,alert.label,width-35,7),x+23,cy-4.5f,7,fade(TEXT,a));
        float left = Math.clamp((alert.until-now)/(float)(alert.until-alert.start),0,1);
        drawRail(x+23,cy+5,width-36,1,left,color,end,.72f*a);
    }

    private void sampleFps(long now, int fps) {
        if (lastSample != 0 && now-lastSample < 200_000_000L) return;
        if (lastSample == 0 || now-lastSample > 1_000_000_000L) Arrays.fill(fpsSamples,fps);
        else {
            System.arraycopy(fpsSamples,1,fpsSamples,0,fpsSamples.length-1);
            fpsSamples[fpsSamples.length-1] = fps;
        }
        lastSample = now;
        float peak = 1;
        for (float sample : fpsSamples) peak = Math.max(sample,peak);
        for (int i=0;i<graph.length;i++) graph[i] = fpsSamples[i]/(peak*1.12f);
    }

    private void drawIdle(LiveFont regular,float a,int color,int end) {
        long second = System.currentTimeMillis()/1000;
        if (second != wallSecond) {
            wallClock = LocalTime.now().format(CLOCK);
            wallSecond = second;
        }
        float cy = y+Math.min(height,23)*.5f;
        Render2D.rect(x+7,cy-4,8,8,fade(color,a*.20f),4);
        Render2D.rect(x+9,cy-2,4,4,fade(color,a),2);
        if (width>=89) Fonts.JOSEFIN.draw("Aegis",x+18,cy-5,9,fade(TEXT,a));
        boolean clock = width>=109;
        float edge = x+width-10;
        fpsLabel.right(regular,mc.getCurrentFps()+" FPS",edge-(clock ? 26 : 0),cy-3,6,fade(TEXT,a));
        if (clock) {
            Render2D.rect(edge-23,cy-3,.6f,6,fade(0x55FFFFFF,a),.3f);
            clockLabel.right(regular,wallClock,edge,cy-3,6,fade(QUIET,a));
        }
        if (height<32) return;
        float reveal = a*Math.clamp((height-32)/13f,0,1);
        signal().draw(x+10,y+23,width-20,15,graph,color,end,2,reveal);
    }

    private static String clean(String text, String fallback) {
        if (text == null || text.isBlank()) return fallback;
        return text.replace('\n',' ').replace('\r',' ').replace('\t',' ').strip();
    }

    private void drawSong(Hud hud,MusicSession song,LiveFont bold,LiveFont regular,String title,
                          int color,int end,float a,float pulse,double dt,boolean reduce) {
        float detail = Math.clamp((height-SMALL)/20f,0,1);
        float size = 15 + 14*detail;
        float artX = x+4+5*detail, artY = y+3.5f+4.5f*detail;
        var cover = song.cover;
        if (cover != uploaded) coverIn = 0;
        coverIn = HudStyle.follow(coverIn,1);
        float inset = (1-coverIn)*size*.12f;
        drawArtwork(cover,artX+inset,artY+inset,size-2*inset,a*coverIn,color,end,pulse,reduce);

        float tx = artX+size+5, meterWidth = 24+5*detail;
        float meterX = x+width-9-meterWidth;
        float available = Math.max(0,meterX-5-tx);
        miniProgress = HudStyle.follow(miniProgress,hud.islandProgress.isValue() && timeline.known() ? 1 : 0);
        float mini = miniProgress*(1-detail);
        float font = 6.8f+1.3f*detail;
        float ty = y+7.5f+3*detail-1.6f*mini;
        boolean scroll = hud.islandScroll.isValue() && !reduce;
        ticker(titleTicker,bold,title,tx,ty,available,font,fade(TEXT,a),scroll,dt);
        if (mini > 0) drawRail(tx,y+15,available,1,timeline.fraction(),color,end,mini*a);
        if (detail>.05f) {
            String artist = clean(song.artist,LiveMusic.external(song) ? "Windows" : "Minecraft");
            ticker(artistTicker,regular,artist,tx,ty+11,available,6.35f,fade(QUIET,a*detail),scroll,dt);
        }

        float meterY = artY+size*.5f;
        if (paused < 1) {
            float h = 11+6*detail;
            signal().draw(meterX,meterY-h*.5f,meterWidth,h,meter.values,color,end,1,a*(1-paused));
        }
        if (paused > 0) {
            float cx = meterX+meterWidth*.5f;
            Render2D.rect(cx-6,meterY-6,12,12,fade(color,.18f*a*paused),6);
            drawPause(cx,meterY,fade(TEXT,a*paused));
        }
        if (height>=48) drawTimeline(regular,color,end,a);
        if (height>=62 && song.manual && width>=96) drawTransport(a,color,end);
    }

    private void ticker(IslandTicker page,LiveFont font,String label,float left,float top,float limit,
                        float size,int ink,boolean scroll,double dt) {
        page.update(label,limit,size,scroll,dt,s -> font.getWidth(s,size));
        float mix = page.blend();
        if (page.outgoing()!=null) font.draw(page.outgoing(),left,top-4*mix,size,fade(ink,1-mix));
        if (!page.current().isEmpty()) font.draw(page.current(),left,top+4*(1-mix),size,fade(ink,mix));
    }

    private void drawTimeline(LiveFont regular,int color,int end,float a) {
        float opacity = Math.clamp((height-48)/8f,0,1)*a;
        String elapsed = timeline.elapsed(), duration = timeline.length();
        float padding = Math.max(25,Math.max(regular.getWidth(elapsed,5.8f),regular.getWidth(duration,5.8f))+5);
        float rail = width-22-2*padding;
        float start = x+11+padding;
        if (rail <= 1) return;
        timeLeft = start+rail+1;
        canToggleTime = opacity>.6f && timeline.known();
        timeHover = HudStyle.follow(timeHover,canToggleTime && pointerX>=timeLeft && pointerX<=x+width
                && pointerY>=y+38 && pointerY<=y+51 ? 1 : 0);
        elapsedLabel.draw(regular,elapsed,x+11,y+41.5f,5.8f,fade(QUIET,opacity));
        lengthLabel.right(regular,duration,x+width-11,y+41.5f,5.8f,
                fade(UiMotion.color(QUIET,TEXT,timeHover),opacity));
        drawRail(start,y+43.5f,rail,2,timeline.fraction(),color,end,opacity);
        if (timeline.known()) {
            float head = start+rail*timeline.fraction();
            Render2D.rect(head-3.5f,y+41,7,7,fade(color,.23f*opacity),3.5f);
            Render2D.rect(head-1.75f,y+42.75f,3.5f,3.5f,fade(TEXT,opacity),1.75f);
        }
    }

    private static void drawRail(float x,float y,float width,float height,float progress,int color,int end,float a) {
        if (width<=0 || a<=0) return;
        Render2D.rect(x,y,width,height,fade(0x44FFFFFF,a),height*.5f);
        float fill = width*progress;
        if (fill<.2f) return;
        int from = fade(color,a), to = fade(UiMotion.color(color,end,progress),a);
        Render2D.gradientRect(x,y,fill,height,new int[]{from,to,to,from},Math.min(fill,height)*.5f);
    }

    private void drawTransport(float a,int color,int end) {
        float cx = x+width*.5f, cy = y+IslandPlayback.BUTTON_Y;
        float reveal = Math.clamp((height-62)/18f,0,1);
        controls = reveal>.6f && media>.7f;
        int hot = controls ? IslandPlayback.button(pointerX-cx,pointerY-y) : -1;
        for (int i=0;i<3;i++) {
            boolean center = i==IslandPlayback.PLAY_PAUSE;
            float px = cx+IslandPlayback.BUTTON_STEP*(i-1);
            float glow = hotButtons[i] = HudStyle.follow(hotButtons[i],hot==i ? 1 : 0);
            hit[i] = HudStyle.follow(hit[i],0);
            float zoom = .8f+.2f*reveal + .09f*glow - .18f*hit[i];
            float r = center ? 11 : 9;
            try (var button = UiPose.around(px,cy,zoom,0,-6*(1-reveal),reveal).push()) {
                int from = fade(color,a*(.2f*glow+(center ? .47f : .10f)));
                int to = fade(end,a*(.16f*glow+(center ? .28f : .06f)));
                Render2D.gradientRect(px-r,cy-r,r*2,r*2,new int[]{from,to,to,from},r);
                if (center) {
                    Render2D.outline(px-r,cy-r,2*r,2*r,.45f,fade(TEXT,(.22f+.2f*glow)*a),r);
                    if (paused<1) drawPause(px,cy,fade(TEXT,a*(1-paused)));
                }
                if (!center || paused>0) {
                    int dir = i == IslandPlayback.PREVIOUS ? -1 : 1;
                    float left = center ? px+.6f : px-.75f*dir;
                    int ink = fade(TEXT,center ? a*paused : a);
                    for (int j=0;j<7;j++) Render2D.rect(left+dir*(j-3)-.6f,cy-3.7f+j*.52f,
                            1.2f,7.4f-j*1.04f,ink,.25f);
                    if (!center) Render2D.rect(px+dir*3.6f-.7f,cy-3.7f,1.4f,7.4f,ink,.6f);
                }
            }
        }
    }

    private static void drawPause(float x,float y,int ink) {
        Render2D.rect(x-2.8f,y-3.5f,2,7,ink,.75f);
        Render2D.rect(x+.8f,y-3.5f,2,7,ink,.75f);
    }

    private boolean updatePointer() {
        pointerX = pointerY = Float.NEGATIVE_INFINITY;
        if (!isChat(mc.currentScreen)) return false;
        var win = mc.getWindow();
        var pose = UiPose.current();
        pointerX = (float)pose.localX(mc.mouse.getScaledX(win)*win.getScaleFactor()*.5);
        pointerY = (float)pose.localY(mc.mouse.getScaledY(win)*win.getScaleFactor()*.5);
        return pointerX>=x && pointerX<=x+width && pointerY>=y && pointerY<=y+height;
    }

    private void drawArtwork(TrackInfo.Cover cover,float left,float top,float size,float a,
                             int color,int end,float pulse,boolean reduce) {
        if (cover != null) {
            if (cover != uploaded) {
                NativeImage image = new NativeImage(64,64,false);
                for (int i=0;i<4096;i++) image.setColorArgb(i%64,i/64,cover.pixels()[i]);
                var texture = new NativeImageBackedTexture(() -> "Aegis album",image);
                mc.getTextureManager().registerTexture(ART,texture);
                uploaded = cover;
            }
            Render2D.texture(ART,left,top,size,size,1f,size*.25f,fade(0xFFFFFFFF,a));
            Render2D.outline(left,top,size,size,.45f,fade(0x46FFFFFF,a),size*.25f);
        } else {
            // A record with a soft groove and a glint tied to playback, not wall time.
            float r = size*.5f, cx = left+r, cy = top+r;
            Render2D.gradientRect9(left,top,size,size,fade(color,a),fade(color,.68f*a),fade(end,a),
                    fade(0xFF17111E,a),fade(0xFF0B0B11,a),fade(0xFF15121A,a),
                    fade(end,.76f*a),fade(0xFF241F2C,a),fade(color,a),r);
            Render2D.outline(cx-r*.82f,cy-r*.82f,size*.82f,size*.82f,.45f,fade(0x30FFFFFF,a),r*.82f);
            float label = r*(.39f+.07f*pulse);
            Render2D.rect(cx-label,cy-label,label*2,label*2,fade(color,a*.76f),label);
            Render2D.rect(cx-r*.13f,cy-r*.13f,size*.13f,size*.13f,fade(TEXT,a),r*.13f);
            double angle = reduce ? -.9 : LiveMusic.seconds(lastSong,frame)*(Math.PI/3);
            float dx = r*.78f*(float)Math.cos(angle), dy = r*.78f*(float)Math.sin(angle);
            Render2D.rect(cx+dx-.65f,cy+dy-.65f,1.3f,1.3f,fade(TEXT,.77f*a),.65f);
        }
    }
}
