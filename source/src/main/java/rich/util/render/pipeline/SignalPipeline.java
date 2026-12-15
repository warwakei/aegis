package rich.util.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public class SignalPipeline {

    private static final Identifier PIPELINE_ID = Identifier.of("rich", "pipeline/signal");
    private static final Identifier VERTEX_SHADER = Identifier.of("rich", "core/signal");
    private static final Identifier FRAGMENT_SHADER = Identifier.of("rich", "core/signal");

    private static final Vector3f MODEL_OFFSET = new Vector3f(0, 0, 0);
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final float FIXED_GUI_SCALE = 2.0f;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(PIPELINE_ID)
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(FRAGMENT_SHADER)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .withUniform("SignalData", UniformType.UNIFORM_BUFFER)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withCull(false)
                    .build()
    );

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final int BUFFER_SIZE = 256;

    private GpuBuffer uniformBuffer;
    private GpuBuffer dummyVertexBuffer;
    private ByteBuffer dataBuffer;
    private boolean initialized = false;

    public SignalPipeline() {
    }

    private void ensureInitialized() {
        if (initialized) return;

        this.dataBuffer = MemoryUtil.memAlloc(BUFFER_SIZE);

        ByteBuffer dummyData = MemoryUtil.memAlloc(4);
        try {
            dummyData.putInt(0);
            dummyData.flip();
            this.dummyVertexBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "minecraft:signal_dummy_vertex",
                    GpuBuffer.USAGE_VERTEX,
                    dummyData
            );
        } finally {
            MemoryUtil.memFree(dummyData);
        }

        initialized = true;
    }

    public void draw(float x, float y, float width, float height, float[] levels,
                     int first, int last, int mode, float opacity) {
        var pose = rich.util.render.UiPose.current();
        if (pose != rich.util.render.UiPose.IDENTITY) {
            x = pose.x(x); y = pose.y(y); width *= pose.scale(); height *= pose.scale();
            opacity *= pose.opacity();
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (levels.length == 0 || width <= 0 || height <= 0 || opacity <= 0 ||
                client.getFramebuffer() == null || rich.util.render.shader.PipelineWarmup.failed(PIPELINE_ID)) return;
        ensureInitialized();
        dataBuffer.clear();
        dataBuffer.putFloat(x).putFloat(y).putFloat(width).putFloat(height);
        dataBuffer.putFloat(client.getWindow().getFramebufferWidth() / FIXED_GUI_SCALE)
                .putFloat(client.getWindow().getFramebufferHeight() / FIXED_GUI_SCALE)
                .putFloat(Math.min(48, levels.length)).putFloat(mode);
        color(first, opacity);
        color(last, opacity);
        for (int i = 0; i < 48; i++) dataBuffer.putFloat(i < levels.length ? levels[i] : 0);
        dataBuffer.flip();
        uploadAndDraw(client);
    }

    private void color(int argb, float opacity) {
        dataBuffer.putFloat(((argb >> 16) & 255) / 255f).putFloat(((argb >> 8) & 255) / 255f)
                .putFloat((argb & 255) / 255f).putFloat((argb >>> 24) / 255f * opacity);
    }

    private void uploadAndDraw(MinecraftClient client) {
        int size = dataBuffer.remaining();
        if (uniformBuffer == null || uniformBuffer.size() < size) {
            if (uniformBuffer != null) {
                uniformBuffer.close();
            }
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "minecraft:signal_uniform",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    size
            );
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniformBuffer.slice(), dataBuffer);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .write(RenderSystem.getModelViewMatrix(),
                        COLOR_MODULATOR,
                        MODEL_OFFSET,
                        TEXTURE_MATRIX);

        try (RenderPass renderPass = encoder.createRenderPass(
                () -> "minecraft:signal_pass",
                client.getFramebuffer().getColorAttachmentView(),
                OptionalInt.empty(),
                client.getFramebuffer().getDepthAttachmentView(),
                OptionalDouble.empty())) {

            renderPass.setPipeline(PIPELINE);
            renderPass.setVertexBuffer(0, dummyVertexBuffer);

            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);
            renderPass.setUniform("SignalData", uniformBuffer);

            boolean timed = rich.util.render.FrameProfiler.startDraw("Signal");
            try { renderPass.draw(0, 6); } finally { rich.util.render.FrameProfiler.endDraw(timed); }
        }
    }

    public void close() {
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (dummyVertexBuffer != null) {
            dummyVertexBuffer.close();
            dummyVertexBuffer = null;
        }
        if (dataBuffer != null) {
            MemoryUtil.memFree(dataBuffer);
            dataBuffer = null;
        }
        initialized = false;
    }
}