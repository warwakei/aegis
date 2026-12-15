package rich.util.sounds;

import net.minecraft.client.sound.AudioStream;
import org.junit.Test;
import javax.sound.sampled.AudioFormat;
import java.io.*;
import java.nio.*;
import static org.junit.Assert.*;

public class AudioMeterTest {
    private static final AudioFormat FORMAT = new AudioFormat(48000,16,2,true,false);
    private static ByteBuffer tone(int hz) {
        ByteBuffer data = ByteBuffer.allocate(4*48000).order(ByteOrder.LITTLE_ENDIAN);
        for (int i=0; i<48000; i++) {
            short sample = (short)(28000 * Math.sin(2*Math.PI*hz*i/48000));
            data.putShort(sample).putShort(sample);
        }
        return data.flip();
    }

    private static void assertPeak(float[] levels, double hz) {
        int peak = 0;
        for (int i=1;i<levels.length;i++) if (levels[i]>levels[peak]) peak = i;
        double expected = Math.log(hz/45) / Math.log(16000.0/45) * (levels.length-1);
        assertEquals(expected, peak, 1.1);
        assertTrue(levels[peak]>.75f);
    }

    @Test public void spectrumTracksPlaybackInsteadOfDecoderReadAhead() {
        var meter = new SpectrumAnalyzer(48000);
        for (int hz : new int[]{110,440,1200,6000}) {
            ByteBuffer pcm = tone(hz);
            meter.append(pcm,FORMAT);
            assertEquals(0,pcm.position());
            assertEquals(192000,pcm.remaining());
        }
        assertPeak(meter.bands(24000),110);
        assertPeak(meter.bands(72000),440);
        assertPeak(meter.bands(120000),1200);
        assertPeak(meter.bands(168000),6000);
    }

    @Test public void wrapAndSilence() {
        var meter = new SpectrumAnalyzer(48000);
        for (int i=0;i<9;i++) meter.append(tone(880),FORMAT);
        meter.append(tone(0),FORMAT);
        assertPeak(meter.bands(8*48000+5000),880);
        assertArrayEquals(new float[32],meter.bands(9*48000+5000),0);
        assertArrayEquals(new float[32],meter.bands(300),0);
    }

    @Test public void unqueueUsesActualFrameCountAndPauseIsStable() throws Exception {
        AudioStream input = new AudioStream() {
            int calls;
            public AudioFormat getFormat() { return FORMAT; }
            public ByteBuffer read(int size) {
                return switch (++calls) {
                    case 1 -> tone(220).limit(160000);
                    case 2 -> tone(880);
                    default -> ByteBuffer.allocate(0);
                };
            }
            public void close() {}
        };
        var session = new MusicSession(net.minecraft.util.Identifier.ofVanilla("music/test"),"test",true);
        try (var stream = new MeteredStream(input,session)) {
            stream.read(192000);
            stream.read(192000);
            assertNull(stream.read(192000));
            stream.processed(1);
            stream.sync(8000,false);
            assertEquals(1,session.seconds(),.00001);
            assertEquals(88000.0/48000,session.duration,.00001);
            assertFalse(session.running());
        }
        assertTrue(session.closed);
    }

    @Test public void oggUsesGranulesAndRate() throws IOException {
        byte[] raw = new byte[350000];
        ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        b.position(28).put((byte)1).put("vorbis".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        b.putInt(40,44100);
        b.position(raw.length-55).putInt(0x5367674F).putShort((short)0).putLong(44100L*183);
        assertEquals(183,TrackInfo.oggDuration(new ByteArrayInputStream(raw)),.00001);
    }

    @Test public void artIsBoundedAndTintComesFromImage() throws Exception {
        var img = new java.awt.image.BufferedImage(120,72,java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y=0;y<72;y++) for (int x=0;x<120;x++) img.setRGB(x,y,0xFF2020);
        var encoded = new ByteArrayOutputStream();
        encoded.write(new byte[100]);
        javax.imageio.ImageIO.write(img,"png",encoded);
        var cover = TrackInfo.embedded(encoded.toByteArray());
        assertEquals(4096,cover.pixels().length);
        assertTrue((cover.accent() >> 16 & 255) > (cover.accent() & 255));
    }
}
