package rich.util.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.*;
import net.minecraft.client.texture.NativeImage;
import rich.command.SetOptions;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.Locale;

/** One optical atlas per completed batch. Only local ray paths cross the API
 * boundary; scene colour is sampled from this frame's OpenGL framebuffer. */
public final class LiveGlass implements AutoCloseable {
    private final GlassTiles geometry = new GlassTiles();
    private final GlassTiles.Tile[] published = new GlassTiles.Tile[GlassTiles.MAX];
    private final GlassBudget budget = new GlassBudget();
    private final GpuTexture[] textures = new GpuTexture[3];
    private final GpuTextureView[] views = new GpuTextureView[3];
    private GlassWorker worker;
    private long frame, readyFrame, last, lastDraw;
    private int index, count, hits, rays, pixels;
    private double gpuMs, uploadMs;
    private boolean broken;
    private final long epoch = System.nanoTime();

    /** First draw is the last safe point for a texture upload before the pass. */
    public GpuTextureView prepare(ByteBuffer uniforms,float x,float y,float w,float h,float corner,
                                  int screenW,int screenH, GlassAppearance look) {
        if (!SetOptions.liveGlass || broken || screenW<=0 || screenH<=0 ||
                x+w<=0 || y+h<=0 || x>=screenW || y>=screenH) return null;
        int slot = geometry.add(w,h,corner,look.bevel.getValue(),look.jitter.getValue(),
                (2*x+w)/screenW-1,(2*y+h)/screenH-1);
        if (slot<0) return null;
        GlassTiles.Shape shape=geometry.requested[slot];
        if (slot==0) receive();
        if (count==0 || frame-readyFrame>3 || budget.pixels()==0) return null;
        GlassTiles.Tile tile = GlassTiles.find(published,count,slot,shape);
        if (tile==null) return null;
        // RT takes a uniform corner radius in radii.x. Its remaining components
        // address this panel in the atlas. Negative Y encodes a live tile, preserving legacy positive radii.
        uniforms.putFloat(52,-1f-tile.offset()).putFloat(56,tile.columns()).putFloat(60,tile.rows());
        hits++;
        return views[index];
    }

    private void receive() {
        if (worker == null || !worker.ready()) return;
        try {
            if (budget.pixels()==0 || worker.pixels==0) return;
            if (frame-worker.frame>3) {
                budget.sample(worker.pixels,worker.workerMs,0);
                return;
            }
            index = (index+1)%views.length;
            long start = System.nanoTime();
            if (textures[index]==null) {
                textures[index] = RenderSystem.getDevice().createTexture(
                        () -> "rich:live_optics",GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                        TextureFormat.RGBA8,2*GlassTiles.STRIDE,GlassTiles.CAP/GlassTiles.STRIDE,1,1);
                views[index] = RenderSystem.getDevice().createTextureView(textures[index]);
            }
            var buffer = worker.data();
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(textures[index],buffer,
                    NativeImage.Format.RGBA,0,0,0,0,2*GlassTiles.STRIDE,buffer.remaining()/8/GlassTiles.STRIDE);
            uploadMs = (System.nanoTime()-start)*1e-6;
            gpuMs = worker.gpuMs;
            rays = worker.bounces;
            pixels = worker.pixels;
            budget.sample(pixels,worker.costMs(),uploadMs);
            count = worker.count;
            readyFrame = worker.frame;
            System.arraycopy(worker.tiles,0,published,0,count);
        } catch (RuntimeException e) {
            broken = true;
            count = 0;
            LoggerFactory.getLogger(LiveGlass.class).warn("Optical atlas unavailable, using static glass",e);
        } finally { worker.release(); }
    }

    private int used, panels, desired;
    private double guiSpan, guiBase;
    private int guiFrames, guiLive, guiSamples, guiLastPixels, guiLastDesired;
    private long guiTime;

    // Chat replaces the dropdown. Retain the last half-second window so that
    // opening chat to inspect performance does not erase the measurement.
    private void measureDropdown(double elapsed,long now) {
        if (panels==0 || !(net.minecraft.client.MinecraftClient.getInstance().currentScreen
                instanceof rich.screens.dropdown.DropdownScreen)) {
            guiFrames = guiLive = 0;
            guiSpan = 0;
            return;
        }
        guiFrames++;
        if (used>0) guiLive++;
        guiSpan+=elapsed;
        if (guiSpan>=500 && guiFrames>=5) {
            guiBase=budget.baselineMs();
            guiSamples=Math.round(100f*guiLive/guiFrames);
            guiLastPixels=used>0 ? pixels : 0;
            guiLastDesired=desired;
            guiTime=now;
            guiFps=Math.round(1000.*guiFrames/guiSpan);
            guiFrames=guiLive=0;
            guiSpan=0;
        }
    }

    private long guiFps;
    public String lastGui() {
        if(guiTime==0) return "";
        return String.format(Locale.ROOT,"Experimental GUI · %d сек. назад · %d FPS · оценка базы %.0f FPS · Live %d%% кадров · %d/%d px",
                (System.nanoTime()-guiTime)/1_000_000_000L,guiFps,guiBase>0 ? 1000/guiBase : 0,guiSamples,guiLastPixels,guiLastDesired);
    }

    public void endFrame() {
        long now = System.nanoTime();
        double ms = last == 0 ? 0 : (now-last)*1e-6;
        last = now;
        used = hits;
        hits = 0;
        panels = geometry.count;
        desired = geometry.desired;
        var profile = RtGlass.profile();
        boolean enabled = !broken && SetOptions.liveGlass && profile!=null && (SetOptions.rtGui || SetOptions.rtHud);
        if (worker!=null && (!enabled || !worker.adapter.equals(profile.adapter) ||
                (panels==0 && now-lastDraw>3_000_000_000L))) {
            worker.close();
            worker=null;
            count=0;
        }
        budget.frame(ms,enabled ? desired : 0);
        measureDropdown(ms,now);
        if (enabled && panels>0) {
            lastDraw = now;
            if (worker==null) worker = new GlassWorker(profile.adapter);
            if (budget.pixels()>0)
                worker.submit(geometry,budget.pixels(),budget.bounces(),frame,(now-epoch)*1e-9f);
        }
        geometry.clear();
        frame++;
    }

    public String status() {
        if (!SetOptions.rtGui && !SetOptions.rtHud) return "065e_rt выключен";
        if (!SetOptions.liveGlass) return "DXR · статический профиль";
        if (broken || worker!=null && worker.failed()) return "DXR · ошибка Live, используется профиль";
        if (panels==0) return "DXR · нет видимых RT-панелей";
        if (worker==null || worker.starting()) return "DXR · запуск";
        if (budget.pixels()==0) return "DXR · замер или ограничение нагрузки, используется профиль";
        if (used==0) return "DXR · ожидаю свежую геометрию, используется профиль";
        return String.format(Locale.ROOT,
                "DXR Live · %d/%d панелей · %d/%d px · до %d отражений · GPU %.3f ms · GL upload %.3f ms · база %.0f FPS",
                used,panels,pixels,desired,rays,gpuMs,uploadMs,1000/budget.baselineMs());
    }

    @Override public void close() {
        if (worker!=null) worker.close();
        worker=null;
        count=0;
        for(int i=0;i<views.length;i++) {
            if (views[i]!=null) views[i].close();
            if (textures[i]!=null) textures[i].close();
            views[i]=null;
            textures[i]=null;
        }
    }
}
