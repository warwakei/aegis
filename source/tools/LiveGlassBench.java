package rich.util.render;

import java.nio.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.CRC32;

/** Standalone JNI smoke test. Run with tools/bench-glass.ps1, no game needed. */
public class LiveGlassBench {
    static ByteBuffer direct(int size) { return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()); }
    static long crc(ByteBuffer b,int length) {
        CRC32 crc = new CRC32();
        crc.update(b.duplicate().clear().limit(length));
        return crc.getValue();
    }
    public static void main(String[] args) throws Exception {
        RtGlass.probe(false).join();
        var profile = RtGlass.profile();
        if (profile == null) throw new IllegalStateException("DXR profile unavailable");
        System.out.println(profile.adapter);
        long handle = RtGlass.openLive(profile.adapter);
        if (handle == 0) throw new IllegalStateException("DXR worker unavailable");
        try {
            var buffers = direct(64*40);
            var results = direct(GlassTiles.CAP*8);
            var tiles = new GlassTiles.Tile[64];
            var inputs = new GlassTiles();
            int[][] hud = {{332,42},{272,74},{216,74},{234,40},{130,40},{332,42},{130,42},{264,86},{172,36}};
            for (int[] dim : hud) inputs.add(new GlassTiles.Shape(dim[0]/2f,dim[1]/2f,9,1,1,.35f,-.5f));
            for (int mode=0;mode<4;mode++) {
                if (mode==2) {
                    inputs.clear();
                    for(int i=0;i<7;i++) inputs.add(new GlassTiles.Shape(106.5f,279,6,1,1,(i-3)*.286f,-.027f));
                }
                int n=inputs.pack(tiles,buffers,mode==0?55000:mode==2?530000:GlassTiles.CAP);
                for (int bounce : new int[]{2,4}) {
                    int count = buffers.remaining()/40;
                    double[] gpu = new double[200], wall = new double[gpu.length];
                    for(int i=-20;i<gpu.length;i++){
                        long then = System.nanoTime();
                        double ms=RtGlass.traceLive(handle,buffers,count,results,n,bounce,i/240f);
                        if(ms<0 || !Double.isFinite(ms)) throw new AssertionError("DXR failed");
                        if(i>=0) {
                            gpu[i]=ms;
                            wall[i]=(System.nanoTime()-then)*1e-6;
                        }
                    }
                    Arrays.sort(gpu); Arrays.sort(wall);
                    System.out.printf(Locale.ROOT,"%d px, %d bounces: GPU p50=%.3f p95=%.3f, worker p50=%.3f p95=%.3f ms%n",
                            n,bounce,gpu[100],gpu[189],wall[100],wall[189]);
                    if (mode>=2) {
                        byte[] bytes = new byte[n*8];
                        results.duplicate().clear().get(bytes);
                        Files.write(Path.of("build/glass/gui"+mode+"-"+bounce+".bin"),bytes);
                    }
                    if (mode==1) {
                        int middle = 8*(332*21+166);
                        if (results.getInt(0)!=0 || Math.abs((results.get(middle+1)&255)-141)>2)
                            throw new AssertionError("invalid optical tile");
                        long a = crc(results,n*8);
                        RtGlass.traceLive(handle,buffers,count,results,n,bounce,4);
                        if(a==crc(results,n*8)) throw new AssertionError("no response to viewpoint");
                        byte[] bytes = new byte[n*8];
                        results.duplicate().clear().get(bytes);
                        Files.write(Path.of("build/glass/live"+bounce+".bin"),bytes);
                    }
                }
            }
            if (Arrays.equals(Files.readAllBytes(Path.of("build/glass/live2.bin")),
                    Files.readAllBytes(Path.of("build/glass/live4.bin")))) throw new AssertionError("bounce count ignored");
        } finally { RtGlass.closeLive(handle); }
    }
}
