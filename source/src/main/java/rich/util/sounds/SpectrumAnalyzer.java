package rich.util.sounds;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.sound.sampled.AudioFormat;

/** Single producer (OpenAL) and single FFT worker. Input is never consumed or mutated. */
public final class SpectrumAnalyzer {
    public static final int BANDS = 32;
    private static final int N = 2048;
    private final float[] ring;
    private final double[] real = new double[N], imaginary = new double[N];
    private final double[] window = new double[N];
    private final int rate;
    private volatile long written;

    public SpectrumAnalyzer(int rate) {
        this(rate, false);
    }

    static SpectrumAnalyzer live(int rate) {
        return new SpectrumAnalyzer(rate, true);
    }

    private SpectrumAnalyzer(int rate, boolean live) {
        this.rate = Math.clamp(rate, 8000, 192000);
        ring = new float[live ? N : this.rate * 7];
        for (int i = 0; i < N; i++) window[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
    }

    public void append(ByteBuffer input, AudioFormat format) {
        if (format.getSampleSizeInBits() != 16 || format.getFrameSize() <= 0) return;
        ByteBuffer b = input.duplicate().order(format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        int channels = format.getChannels();
        if (channels != 1 && channels != 2) return;
        long cursor = written;
        while (b.remaining() >= channels * 2) {
            float sample = b.getShort() / 32768f;
            if (channels == 2) sample = (sample + b.getShort() / 32768f) * .5f;
            ring[(int)(cursor++ % ring.length)] = sample;
        }
        written = cursor;
    }

    /** WASAPI supplies stereo float PCM. Retain one FFT window per channel. */
    float[] liveBands(FloatBuffer stereo, int frames, int channel) {
        long cursor = written;
        int skip = Math.max(0, frames - N);
        cursor += skip;
        for (int i = skip; i < frames; i++) {
            float value = stereo.get(2 * i + channel);
            ring[(int)(cursor++ % ring.length)] = Float.isFinite(value) ? value : 0;
        }
        written = cursor;
        return bands(cursor - N / 2);
    }

    public long frames() { return written; }

    /** Center analysis on the actual source cursor, not the end of the OpenAL queue. */
    public float[] bands(long cursor) {
        long end = written;
        long start = cursor - N / 2;
        for (int i = 0; i < N; i++) {
            long frame = start + i;
            double sample = frame >= Math.max(0, end - ring.length) && frame < end
                    ? ring[(int)(frame % ring.length)] : 0;
            int reversed = Integer.reverse(i) >>> (32 - Integer.numberOfTrailingZeros(N));
            real[reversed] = sample * window[i];
            imaginary[reversed] = 0;
        }
        for (int step = 2; step <= N; step <<= 1) {
            int half = step / 2;
            double dr = Math.cos(-2 * Math.PI / step), di = Math.sin(-2 * Math.PI / step);
            for (int j = 0; j < N; j += step) {
                double wr = 1, wi = 0;
                for (int a = j; a < j + half; a++) {
                    int b = a + half;
                    double re = wr * real[b] - wi * imaginary[b];
                    double im = wr * imaginary[b] + wi * real[b];
                    real[b] = real[a] - re;
                    imaginary[b] = imaginary[a] - im;
                    real[a] += re;
                    imaginary[a] += im;
                    double next = wr * dr - wi * di;
                    wi = wr * di + wi * dr;
                    wr = next;
                }
            }
        }
        float[] bands = new float[BANDS];
        double top = Math.min(16000, rate / 2.0);
        // Logarithmic frequency scale with fractional bin placement at the low end.
        for (int k = 1; k < N / 2; k++) {
            double hz = k * (double)rate / N;
            if (hz > top) break;
            double band = Math.max(0, Math.log(hz / 45) / Math.log(top / 45) * (BANDS - 1));
            double amplitude = Math.hypot(real[k], imaginary[k]) * (4.0 / N);
            float level = (float)Math.clamp((20 * Math.log10(amplitude + 1e-8) + 68) / 64, 0, 1);
            int i = Math.min(BANDS - 1, (int)band);
            float f = (float)(band - i);
            bands[i] = Math.max(bands[i], level * (1 - f * f));
            if (i + 1 < BANDS) bands[i + 1] = Math.max(bands[i + 1], level * (2 * f - f * f));
        }
        return bands;
    }
}
