package rich.util.sounds;

import net.minecraft.client.sound.AudioStream;
import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;

/** Only accessed on Minecraft's sound executor. AL_SAMPLE_OFFSET is relative
 * to the start of the still-queued buffers, including any processed ones. */
public final class MeteredStream implements AudioStream {
    private final AudioStream source;
    public final MusicSession session;
    private final ArrayDeque<Integer> queued = new ArrayDeque<>();
    private final SpectrumAnalyzer analyzer;
    private long removed;
    public boolean held;

    public MeteredStream(AudioStream source, MusicSession session) {
        this.source = source;
        this.session = session;
        analyzer = session.attach((int)source.getFormat().getSampleRate());
    }

    @Override public AudioFormat getFormat() { return source.getFormat(); }

    @Override public ByteBuffer read(int size) throws IOException {
        ByteBuffer pcm = source.read(size);
        if (pcm == null || !pcm.hasRemaining()) {
            session.duration = analyzer.frames() / (double)getFormat().getSampleRate();
            return null;
        }
        queued.add(pcm.remaining() / getFormat().getFrameSize());
        analyzer.append(pcm, getFormat());
        return pcm;
    }

    public void processed(int count) {
        while (count-- > 0 && !queued.isEmpty()) removed += queued.removeFirst();
    }

    public void sync(int sampleOffset, boolean running) {
        session.update(removed + Math.max(0, sampleOffset), running);
    }

    @Override public void close() throws IOException {
        session.close();
        source.close();
    }
}
