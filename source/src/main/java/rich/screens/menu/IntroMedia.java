package rich.screens.menu;

import net.minecraft.client.texture.NativeImage;

import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.concurrent.ArrayBlockingQueue;

/** Decodes the bundled intro away from the render thread. */
final class IntroMedia implements AutoCloseable {
    record Frame(int index, NativeImage image) implements AutoCloseable {
        @Override public void close() { image.close(); }
    }

    private static final String ROOT = "/assets/rich/intro/";
    private final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(4);
    private final Thread decoder;
    private Thread audio;
    private volatile SourceDataLine line;
    private volatile boolean closed, failed;
    volatile float volume = .75f;

    IntroMedia() {
        decoder = new Thread(this::decode, "Aegis intro video");
        decoder.setDaemon(true);
        decoder.start();
    }

    boolean failed() { return failed; }
    Frame poll() { return frames.poll(); }
    Frame peek() { return frames.peek(); }

    private void decode() {
        try (var raw = IntroMedia.class.getResourceAsStream(ROOT + "frames.bin")) {
            if (raw == null) throw new IOException("Missing intro video");
            try (var input = new DataInputStream(new BufferedInputStream(raw))) {
                if (input.readInt() != 0x41454749 || input.readInt() != 30)
                    throw new IOException("Invalid intro video");
                for (int index = 0; !closed; index++) {
                    int first = input.read();
                    if (first < 0) break;
                    int size = (first << 24) | (input.readUnsignedByte() << 16)
                            | (input.readUnsignedByte() << 8) | input.readUnsignedByte();
                    if (size <= 0 || size > 8_000_000) throw new IOException("Invalid frame size");
                    byte[] bytes = input.readNBytes(size);
                    if (bytes.length != size) throw new IOException("Incomplete frame");
                    var jpeg = javax.imageio.ImageIO.read(new ByteArrayInputStream(bytes));
                    if (jpeg == null) throw new IOException("Invalid JPEG frame " + index);
                    int w = jpeg.getWidth(), h = jpeg.getHeight();
                    int[] pixels = jpeg.getRGB(0, 0, w, h, null, 0, w);
                    NativeImage image = new NativeImage(w, h, false);
                    for (int y = 0, i = 0; y < h; y++)
                        for (int x = 0; x < w; x++) image.setColorArgb(x, y, pixels[i++]);
                    Frame frame = new Frame(index, image);
                    try {
                        frames.put(frame);
                    } catch (InterruptedException e) {
                        frame.close();
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        } catch (Exception e) {
            if (!closed) {
                org.slf4j.LoggerFactory.getLogger(IntroMedia.class).warn("Intro video failed", e);
                failed = true;
            }
        }
    }

    void startAudio() {
        if (closed || audio != null) return;
        audio = new Thread(this::playAudio, "Aegis intro audio");
        audio.setDaemon(true);
        audio.start();
    }

    private void playAudio() {
        try (var raw = IntroMedia.class.getResourceAsStream(ROOT + "audio.wav")) {
            if (raw == null) return;
            try (var stream = AudioSystem.getAudioInputStream(new BufferedInputStream(raw))) {
                var output = AudioSystem.getSourceDataLine(stream.getFormat());
                line = output;
                output.open(stream.getFormat());
                if (closed) return;
                output.start();
                byte[] buffer = new byte[4096];
                int count;
                while (!closed && (count = stream.read(buffer)) != -1) {
                    float gain = volume;
                    for (int i = 0; i + 1 < count; i += 2) {
                        short sample = (short) ((buffer[i] & 255) | (buffer[i + 1] << 8));
                        int scaled = Math.round(sample * gain);
                        buffer[i] = (byte) scaled;
                        buffer[i + 1] = (byte) (scaled >> 8);
                    }
                    output.write(buffer, 0, count);
                }
                if (!closed) output.drain();
            }
        } catch (Exception ignored) {
            if (!closed) org.slf4j.LoggerFactory.getLogger(IntroMedia.class).warn("Intro audio failed", ignored);
            // Video can still play when no audio device is available.
        } finally {
            SourceDataLine output = line;
            if (output != null) output.close();
        }
    }

    @Override public void close() {
        closed = true;
        decoder.interrupt();
        if (audio != null) audio.interrupt();
        SourceDataLine output = line;
        if (output != null) { output.stop(); output.flush(); output.close(); }
        Frame frame;
        while ((frame = frames.poll()) != null) frame.close();
    }
}
