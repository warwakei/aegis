package rich.util.render;

import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL33C.*;
import static org.lwjgl.glfw.GLFW.*;

/** Standalone stress scene, NOT game FPS. Same worker, uniforms, GL pass and
 * atlas upload as the mod. Seven 213 x 558 panels match the reference layout.
 * glFinish intentionally serializes measurements including driver overhead. */
public class GlassGuiBench {
    static final int W=1584,H=594;
    static final GlassTiles geometry=new GlassTiles();
    static final int[] textures=new int[3];
    static final ByteBuffer u=direct(160);
    static int index;
    static ByteBuffer direct(int size) { return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()); }
    static int shader(int type,String name) throws Exception {
        int shader=glCreateShader(type);
        glShaderSource(shader,Files.readString(Path.of("src/main/resources/assets/rich/shaders/core",name)));
        glCompileShader(shader);
        if(glGetShaderi(shader,GL_COMPILE_STATUS)==0) throw new AssertionError(glGetShaderInfoLog(shader));
        return shader;
    }
    static void block(int program, String name,int binding,ByteBuffer data) {
        glUniformBlockBinding(program,glGetUniformBlockIndex(program,name),binding);
        int buf=glGenBuffers();
        glBindBuffer(GL_UNIFORM_BUFFER,buf);
        glBufferData(GL_UNIFORM_BUFFER,data,GL_DYNAMIC_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER,binding,buf);
    }
    static int texture(int w,int h, ByteBuffer image) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,image);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        return id;
    }
    static void setup(RtGlass.Profile profile) throws Exception {
        GL.createCapabilities();
        System.out.println(glGetString(GL_RENDERER));
        glBindVertexArray(glGenVertexArrays());
        glViewport(0,0,W,H);
        int program=glCreateProgram();
        glAttachShader(program,shader(GL_VERTEX_SHADER,"blur.vsh"));
        glAttachShader(program,shader(GL_FRAGMENT_SHADER,"gui_glass_rt.fsh"));
        glLinkProgram(program);
        if(glGetProgrami(program,GL_LINK_STATUS)==0) throw new AssertionError(glGetProgramInfoLog(program));
        glUseProgram(program);
        ByteBuffer table=direct(RtGlass.BYTES);
        profile.write(table);
        block(program,"OpticalProfile",1,table.flip());
        block(program,"BlurData",0,u);
        glUniform1i(glGetUniformLocation(program,"OriginalScene"),0);
        glUniform1i(glGetUniformLocation(program,"Sampler0"),0);
        glUniform1i(glGetUniformLocation(program,"LiveOptics"),1);
        ByteBuffer pixels=direct(W*H*4);
        for(int y=0;y<H;y++) for(int x=0;x<W;x++)
            pixels.putInt((((x/11)^(y/17))&1)==0?0xff653219:0xff9fdfbe);
        glActiveTexture(GL_TEXTURE0);
        texture(W,H,pixels.flip());
        glActiveTexture(GL_TEXTURE1);
        for(int i=0;i<3;i++) textures[i]=texture(2048,1024,null);
        for(int i=0;i<7;i++)
            geometry.add(new GlassTiles.Shape(106.5f,279,6,1,1,(i-3)*.286f,-.027f));
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
    }
    static void draw(GlassTiles.Tile[] map) { draw(map,true); }
    static void draw(GlassTiles.Tile[] map,boolean finish) {
        for(int j=0;j<7;j++){
            var tile=map==null?null:map[j];
            u.clear().asFloatBuffer().put(new float[]{
                3+113*j,5,106.5f,279,W/2,H/2,2,3.8f,W,H,4,1,
                6,tile==null?6:-1-tile.offset(),tile==null?6:tile.columns(),tile==null?6:tile.rows(),
                .075f,.055f,.17f,.84f,1.65f,1,1.05f,1.37f,1.08f,1.01f,1,.1f,.18f,234,1,1,
                .25f,.4f,.68f,.29f,0,0,0,0});
            glBufferSubData(GL_UNIFORM_BUFFER,0,u);
            glDrawArrays(GL_TRIANGLES,0,6);
        }
        if(finish) glFinish();
        if(glGetError()!=0) throw new AssertionError("GL error");
    }
    static long checksum() {
        ByteBuffer rgb=direct(W*H*4);
        glReadPixels(0,0,W,H,GL_RGBA,GL_UNSIGNED_BYTE,rgb);
        var crc=new java.util.zip.CRC32();
        crc.update(rgb);
        return crc.getValue();
    }
    static void upload(GlassWorker worker) {
        glBindTexture(GL_TEXTURE_2D,textures[index++%3]);
        var data=worker.data();
        glTexSubImage2D(GL_TEXTURE_2D,0,0,0,2048,data.remaining()/8192,GL_RGBA,GL_UNSIGNED_BYTE,data);
    }
    static double bench(GlassWorker worker, int cap, int bounces, long reference) {
        double[] wall=new double[180], gl=new double[wall.length], uploads=new double[wall.length];
        for(int i=-40;i<wall.length;i++){
            long start=System.nanoTime();
            if(worker!=null){
                if (!worker.submit(geometry,cap,bounces,i,i/285f)) throw new AssertionError("not submitted");
                // Worst-case serialized round trip, only in this test. Never wait in Minecraft.
                while(!worker.ready()) {
                    if(worker.failed() || System.nanoTime()-start>2000000000L) throw new AssertionError("timeout");
                    Thread.onSpinWait();
                }
            }
            long ready=System.nanoTime();
            if(worker!=null) upload(worker);
            long uploaded=System.nanoTime();
            draw(worker==null?null:worker.tiles);
            long end=System.nanoTime();
            if(i>=0) {
                wall[i]=(end-start)*1e-6;
                gl[i]=(end-ready)*1e-6;
                uploads[i]=(uploaded-ready)*1e-6;
            }
            if(worker!=null) worker.release();
        }
        if(worker!=null && checksum()==reference) throw new AssertionError("optical atlas didn't affect pixels");
        Arrays.sort(wall); Arrays.sort(gl); Arrays.sort(uploads);
        System.out.printf(Locale.ROOT,"pixels=%d bounces=%d | serial ms median %.3f p95 %.3f | GL incl upload %.3f | upload CPU %.3f%n",
                worker==null?0:worker.pixels,bounces,wall[90],wall[170],gl[90],uploads[90]);
        return wall[90];
    }
    /** Pace non-GL work to model a 285 FPS baseline. It is CPU delay, not a
     * simulated world renderer. This validates handoff and budgeting only. */
    static void adaptive(GlassWorker worker, double reference, int extraPasses) {
        GlassBudget budget = new GlassBudget();
        var published = new GlassTiles.Tile[GlassTiles.MAX];
        int ready=-9, live=0, fresh=0, samples=0;
        long total=0;
        double[] frames = new double[480];
        for (int i=0;i<frames.length+160;i++) {
            long start=System.nanoTime();
            // Optional GPU contention: submit repeated reference shading on the same adapter.
            for(int j=0;j<extraPasses;j++) draw(null,false);
            long until=start+(long)(Math.max(0,1000./285-reference*(1+extraPasses))*1e6);
            while(System.nanoTime()<until) Thread.onSpinWait();
            if(worker.ready()) {
                if(i-worker.frame<=3 && budget.pixels()>0) {
                    long then=System.nanoTime();
                    upload(worker);
                    budget.sample(worker.pixels,worker.costMs(),(System.nanoTime()-then)*1e-6);
                    System.arraycopy(worker.tiles,0,published,0,7);
                    ready=(int)worker.frame;
                    if(i>=160) { fresh++; samples+=worker.pixels; }
                }
                worker.release();
            }
            boolean active=budget.pixels()>0 && i-ready<=3;
            draw(active?published:null);
            long elapsed=System.nanoTime()-start;
            if(i>=160) {
                if(active) live++;
                total+=elapsed;
                frames[i-160]=elapsed*1e-6;
            }
            int before=budget.pixels();
            budget.frame(elapsed*1e-6,geometry.desired);
            if(Boolean.getBoolean("glass.debug") && (i%64==0 || before>0 && budget.pixels()==0))
                System.out.printf("i=%d baseline=%.3f frame=%.3f budget=%d GPU=%.3f cost=%.3f age=%d%n",
                        i,budget.baselineMs(),elapsed*1e-6,budget.pixels(),worker.gpuMs,worker.costMs(),i-ready);
            if(i<frames.length+159 && budget.pixels()>0)
                worker.submit(geometry,budget.pixels(),budget.bounces(),i,i/285f);
        }
        Arrays.sort(frames);
        System.out.printf(Locale.ROOT,"Paced GL/DXR test (%d extra GL passes, no game): baseline %.1f, avg %.1f FPS, frame median %.3f p95 %.3f ms, 1%% low %.1f FPS, live %d/%d fresh %d, mean %d pixels%n",
                extraPasses,1000/budget.baselineMs(),frames.length*1e9/total,frames[240],frames[455],1000/Arrays.stream(frames,475,480).average().orElseThrow(),live,frames.length,fresh,samples/Math.max(1,fresh));
        if (fresh==0) throw new AssertionError("no live frames");
    }

    public static void main(String[] args) throws Exception {
        RtGlass.probe(false).join();
        var profile=Objects.requireNonNull(RtGlass.profile());
        if(!glfwInit()) throw new AssertionError("GLFW");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        long window=glfwCreateWindow(W,H,"Glass bench",0,0);
        if(window==0) throw new AssertionError("GLFW context");
        glfwMakeContextCurrent(window);
        try(var worker=new GlassWorker(profile.adapter)){
            setup(profile);
            // Warm caches and bring the adapter out of its desktop clock state.
            for(int i=0;i<320;i++) draw(null);
            double reference=bench(null,0,0,0);
            long hash=checksum();
            while(worker.starting()) Thread.sleep(5);
            if (args.length==0) {
                for (int cap:new int[]{350000,530000,GlassTiles.CAP}) {
                    double ms=bench(worker,cap,2,hash);
                    System.out.printf(Locale.ROOT,"serial delta +%.3f ms%n",ms-reference);
                }
                bench(worker,GlassTiles.CAP,4,hash);
            }
            adaptive(worker,reference,0);
            adaptive(worker,reference,4);
        } finally {
            glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
