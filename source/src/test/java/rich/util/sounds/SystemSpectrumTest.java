package rich.util.sounds;

import java.nio.FloatBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

public class SystemSpectrumTest {
    private static FloatBuffer tone(int n, int hz, int rate, float left, float right) {
        FloatBuffer pcm = FloatBuffer.allocate(n * 2);
        for (int i = 0; i < n; i++) {
            float sample = (float) Math.sin(i * 2 * Math.PI * hz / rate);
            pcm.put(left * sample).put(right * sample);
        }
        return pcm.flip();
    }

    private static void peak(float[] bands, int hz) {
        assertNotNull(bands);
        assertEquals(SpectrumAnalyzer.BANDS, bands.length);
        int strongest = 0;
        for (int i = 0; i < bands.length; i++) {
            assertTrue(bands[i] >= 0 && bands[i] <= 1);
            if (bands[i] > bands[strongest]) strongest = i;
        }
        double expected = Math.log(hz / 45.) / Math.log(16000. / 45) * (bands.length - 1);
        assertEquals(expected, strongest, 1.1);
        assertTrue(bands[strongest] > .65f);
    }

    @Test public void wideStereoSurvivesPhaseCancellationAndReplacesOldFrames() {
        var meter = new SystemSpectrum.Stereo(48000);
        var stereo = tone(2048, 750, 48000, 1, -1);
        peak(meter.analyze(stereo, 2048), 750);
        assertEquals(0, stereo.position());
        peak(meter.analyze(tone(4096, 6000, 48000, 0, 1), 4096), 6000);
        assertNull(meter.analyze(FloatBuffer.allocate(4096), 2048));
    }

    @Test public void smallPacketsAndInvalidInputs() {
        var meter = new SystemSpectrum.Stereo(44100);
        float[] bands = null;
        for (int i = 0; i < 6; i++)
            bands = meter.analyze(tone(441, 1000, 44100, 1, 0), 441);
        peak(bands, 1000);
        FloatBuffer silence = FloatBuffer.allocate(4096);
        silence.put(21, Float.NaN);
        silence.put(26, Float.POSITIVE_INFINITY);
        assertNull(meter.analyze(silence, 2048));
    }
}
