package rich.util.sounds;

import net.minecraft.client.sound.AudioStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import javax.sound.sampled.spi.AudioFileReader;
import javax.sound.sampled.spi.FormatConversionProvider;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Locale;

public final class LocalAudioStream implements AudioStream {
    private final AudioInputStream decoded;
    private final AudioFormat format;

    public LocalAudioStream(Path path) throws IOException {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        try {
            AudioInputStream source;
            FormatConversionProvider converter;
            if (name.endsWith(".mp3")) {
                AudioFileReader reader = new javazoom.spi.mpeg.sampled.file.MpegAudioFileReader();
                source = reader.getAudioInputStream(path.toFile());
                converter = new javazoom.spi.mpeg.sampled.convert.MpegFormatConversionProvider();
            } else if (name.endsWith(".flac")) {
                AudioFileReader reader = new org.jflac.sound.spi.FlacAudioFileReader();
                source = reader.getAudioInputStream(path.toFile());
                converter = new org.jflac.sound.spi.FlacFormatConversionProvider();
            } else {
                source = AudioSystem.getAudioInputStream(path.toFile());
                converter = null;
            }
            AudioFormat original = source.getFormat();
            if (original.getChannels() < 1 || original.getChannels() > 2) {
                source.close();
                throw new IOException("Only mono and stereo audio are supported");
            }
            format = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, original.getSampleRate(),
                    16, original.getChannels(), original.getChannels() * 2, original.getSampleRate(), false);
            try {
                decoded = converter == null ? AudioSystem.getAudioInputStream(format, source)
                        : converter.getAudioInputStream(format, source);
            } catch (IllegalArgumentException e) {
                source.close();
                throw new IOException("Cannot decode audio", e);
            }
        } catch (UnsupportedAudioFileException e) {
            throw new IOException("Unsupported audio format", e);
        }
    }

    @Override
    public AudioFormat getFormat() {
        return format;
    }

    @Override
    public ByteBuffer read(int size) throws IOException {
        int aligned = Math.max(format.getFrameSize(), size - size % format.getFrameSize());
        byte[] bytes = decoded.readNBytes(aligned);
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length);
        buffer.put(bytes);
        buffer.flip();
        return buffer;
    }

    @Override
    public void close() throws IOException {
        decoded.close();
    }
}
