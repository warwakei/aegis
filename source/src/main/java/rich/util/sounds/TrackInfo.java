package rich.util.sounds;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;
import javax.imageio.ImageIO;
import javax.sound.sampled.AudioSystem;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Metadata runs independently of playback. A missing tag never prevents playback. */
public final class TrackInfo {
    private static final int CAP = 8 * 1024 * 1024;
    public record Cover(int[] pixels, int accent) {}
    private TrackInfo() {}

    public static void load(MusicSession song, Path file) {
        var resource = file == null ? MinecraftClient.getInstance().getResourceManager().getResource(song.resource) : null;
        CompletableFuture.runAsync(() -> {
            try {
                if (file == null) {
                    if (resource.isPresent()) try (var in = resource.get().getInputStream()) {
                        song.duration = oggDuration(in);
                    }
                    return;
                }
                String name = file.getFileName().toString();
                song.title = name.substring(0, name.lastIndexOf('.'));
                String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                switch (ext) {
                    case "mp3" -> {
                        var props = new javazoom.spi.mpeg.sampled.file.MpegAudioFileReader()
                                .getAudioFileFormat(file.toFile()).properties();
                        if (props.get("duration") instanceof Number n) song.duration = n.doubleValue() / 1e6;
                        if (props.get("author") instanceof String s && !s.isBlank()) song.artist = s.strip();
                        if (props.get("title") instanceof String s && !s.isBlank()) song.title = s.strip();
                        try (var in = new DataInputStream(Files.newInputStream(file))) {
                            byte[] header = in.readNBytes(10);
                            if (header.length == 10 && header[0] == 'I' && header[1] == 'D' && header[2] == '3') {
                                int size = 0;
                                for (int i = 6; i < 10; i++) size = (size << 7) | (header[i] & 127);
                                song.cover = embedded(in.readNBytes(Math.min(CAP, size)));
                            }
                        }
                    }
                    case "flac" -> {
                        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                            if (in.readInt() != 0x664c6143) break;
                            int type;
                            do {
                                type = in.readUnsignedByte();
                                int len = (in.readUnsignedByte() << 16) | in.readUnsignedShort();
                                if ((type & 127) == 0 && len == 34) {
                                    byte[] info = in.readNBytes(34);
                                    long v = ByteBuffer.wrap(info).getLong(10);
                                    if ((v >>> 44) > 0) song.duration = (v & 0xFFFFFFFFFL) / (double)(v >>> 44);
                                } else if ((type & 127) == 6 && len <= CAP) {
                                    song.cover = embedded(in.readNBytes(len));
                                    break;
                                } else in.skipNBytes(len);
                            } while ((type & 128) == 0 && !song.closed);
                        }
                    }
                    case "wav" -> {
                        var format = AudioSystem.getAudioFileFormat(file.toFile());
                        if (format.getFrameLength() > 0) song.duration = format.getFrameLength() / format.getFormat().getFrameRate();
                    }
                    case "ogg" -> {
                        try (var in = Files.newInputStream(file)) { song.duration = oggDuration(in); }
                    }
                }
            } catch (Exception ignored) {
                // Incomplete metadata: the stream still reports duration at EOF.
            }
            if (file != null && song.cover == null && !song.closed) {
                for (String name : new String[]{"cover.jpg", "cover.png", "folder.jpg"}) {
                    Path art = file.resolveSibling(name);
                    try {
                        if (Files.isRegularFile(art) && Files.size(art) <= CAP)
                            song.cover = embedded(Files.readAllBytes(art));
                    } catch (IOException ignored) {}
                    if (song.cover != null) break;
                }
            }
        }, Util.getIoWorkerExecutor());
    }

    /** Vorbis sample rate and final granule. Keep only the tail, even for long tracks. */
    static double oggDuration(InputStream input) throws IOException {
        byte[] head = input.readNBytes(4096);
        int rate = 0;
        for (int i = 0; i + 16 <= head.length; i++) {
            if (head[i] == 1 && head[i+1] == 'v' && head[i+2] == 'o' && head[i+3] == 'r'
                    && head[i+4] == 'b' && head[i+5] == 'i' && head[i+6] == 's') {
                rate = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getInt(i + 12);
                break;
            }
        }
        if (rate <= 0) return 0;
        byte[] buf = new byte[131072];
        System.arraycopy(head, 0, buf, 0, head.length);
        int size = head.length;
        while (true) {
            if (size == buf.length) {
                System.arraycopy(buf, 65536, buf, 0, 65536);
                size = 65536;
            }
            int n = input.read(buf, size, buf.length - size);
            if (n <= 0) break;
            size += n;
        }
        for (int i = size - 27; i >= 0; i--) {
            if (buf[i] == 'O' && buf[i+1] == 'g' && buf[i+2] == 'g' && buf[i+3] == 'S' && buf[i+4] == 0) {
                long samples = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).getLong(i + 6);
                if (samples > 0) return samples / (double)rate;
            }
        }
        return 0;
    }

    static Cover embedded(byte[] tag) throws IOException {
        for (int i = 0; i < tag.length - 8; i++) {
            boolean png = tag[i] == (byte)137 && tag[i+1] == 'P' && tag[i+2] == 'N' && tag[i+3] == 'G';
            boolean jpg = tag[i] == -1 && tag[i+1] == (byte)216 && tag[i+2] == -1;
            if (!png && !jpg) continue;
            try (var stream = new javax.imageio.stream.MemoryCacheImageInputStream(
                    new ByteArrayInputStream(tag, i, tag.length - i))) {
                var readers = ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) continue;
                var reader = readers.next();
                BufferedImage img;
                try {
                    reader.setInput(stream);
                    int w = reader.getWidth(0), h = reader.getHeight(0);
                    if (w < 1 || h < 1 || (long)w * h > 32_000_000L) return null;
                    var opt = reader.getDefaultReadParam();
                    int step = Math.max(1, Math.min(w, h) / 128);
                    opt.setSourceSubsampling(step, step, 0, 0);
                    img = reader.read(0, opt);
                } finally { reader.dispose(); }
                BufferedImage small = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
                var g = small.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                int side = Math.min(img.getWidth(), img.getHeight());
                int x = (img.getWidth()-side)/2, y = (img.getHeight()-side)/2;
                g.drawImage(img, 0, 0, 64, 64, x, y, x + side, y + side, null);
                g.dispose();
                int[] pixels = small.getRGB(0,0,64,64,null,0,64);
                float[] bins = new float[24], hsb = new float[3];
                for (int p : pixels) {
                    Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, hsb);
                    bins[(int)(hsb[0]*24)%24] += hsb[1]*hsb[1]*hsb[2]*(p>>>24)/255f;
                }
                int best = 0;
                for (int j=1; j<24; j++) if (bins[j] > bins[best]) best = j;
                return new Cover(pixels, bins[best] < 4 ? 0 : Color.HSBtoRGB((best+.5f)/24, .58f, 1));
            }
        }
        return null;
    }
}
