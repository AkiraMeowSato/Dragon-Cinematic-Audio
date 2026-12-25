package personal.dragonaudio;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;
import javax.sound.sampled.*;
import javazoom.jl.decoder.*;
import com.mojang.blaze3d.audio.OggAudioStream;

/** Converts WAV, OGG Vorbis and MP3 to 44.1 kHz PCM without any external program. */
final class Decode {
    private Decode() {}

    static boolean handles(Path file) { return name(file).matches(".*\\.(wav|ogg|mp3)"); }
    private static String name(Path file) { return file.getFileName().toString().toLowerCase(Locale.ROOT); }

    /** Returns the title and album, or empty strings. */
    static String[] convert(Path source, Path target, int channels) throws Exception {
        String name = name(source);
        try (var out = new Sink(target, channels)) {
            if (name.endsWith(".mp3")) mp3(source, out);
            else if (name.endsWith(".ogg")) ogg(source, out);
            else wav(source, out);
            out.finish();
        }
        if (Files.size(target) < channels * 2L) throw new IOException("The file contains no audio");
        return name.endsWith(".mp3") ? id3(source) : name.endsWith(".ogg") ? vorbisTags(source) : new String[]{"", ""};
    }

    private static void wav(Path source, Sink out) throws Exception {
        try (var in = AudioSystem.getAudioInputStream(source.toFile())) {
            var from = in.getFormat();
            var plain = new AudioFormat(from.getSampleRate(), 16, from.getChannels(), true, false);
            try (var pcm = AudioSystem.getAudioInputStream(plain, in)) {
                out.format(from.getSampleRate(), from.getChannels());
                byte[] block = new byte[plain.getFrameSize() * 4096];
                for (int n; (n = pcm.readNBytes(block, 0, block.length)) > 0; )
                    for (int i = 0; i + 1 < n; i += 2) out.accept((block[i] & 0xff | block[i + 1] << 8) / 32768f);
            }
        }
    }

    private static void ogg(Path source, Sink out) throws IOException {
        try (var in = new OggAudioStream(new BufferedInputStream(Files.newInputStream(source)))) {
            out.format(in.getFormat().getSampleRate(), in.getFormat().getChannels());
            for (java.nio.ByteBuffer block; (block = in.read(1 << 16)) != null && block.hasRemaining(); ) {
                var pcm = block.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                while (pcm.hasRemaining()) out.accept(pcm.get() / 32768f);
                if (out.failure != null) throw out.failure;
            }
        }
    }

    private static void mp3(Path source, Sink out) throws Exception {
        try (var file = new BufferedInputStream(Files.newInputStream(source), 1 << 16)) {
            var stream = new Bitstream(file);
            var decoder = new Decoder();
            int frames = 0;
            for (Header header; (header = stream.readFrame()) != null; frames++) {
                var samples = (SampleBuffer)decoder.decodeFrame(header, stream);
                if (frames == 0) out.format(samples.getSampleFrequency(), samples.getChannelCount());
                short[] data = samples.getBuffer();
                for (int i = 0; i < samples.getBufferLength(); i++) out.accept(data[i] / 32768f);
                stream.closeFrame();
            }
            if (frames == 0) throw new IOException("No MP3 audio found");
        }
    }

    /** Mixes to the requested channel count, then resamples with a cubic curve. */
    private static final class Sink implements Closeable {
        private final OutputStream file;
        private final byte[] block = new byte[1 << 16];
        private int used;
        private final int channels;
        private final float[] frame;
        private final double[][] recent;
        private float[] input = new float[1];
        private int filled;
        private double step = 1, position;
        private long received;
        IOException failure;

        Sink(Path target, int channels) throws IOException {
            file = Files.newOutputStream(target);
            this.channels = channels;
            frame = new float[channels];
            recent = new double[channels][4];
        }

        void format(float rate, int sourceChannels) throws IOException {
            if (rate <= 0 || sourceChannels < 1) throw new IOException("Unsupported audio format");
            input = new float[sourceChannels];
            step = rate / 44100.0;
        }

        void accept(float value) {
            input[filled++] = value;
            if (filled < input.length) return;
            filled = 0;
            if (channels == 1) {
                float sum = 0;
                for (float part : input) sum += part;
                frame[0] = sum / input.length;
            } else for (int c = 0; c < channels; c++) frame[c] = input[Math.min(c, input.length - 1)];
            push();
        }

        private void push() {
            for (int c = 0; c < channels; c++) {
                var r = recent[c];
                if (received == 0) r[1] = r[2] = r[3] = frame[c];
                r[0] = r[1]; r[1] = r[2]; r[2] = r[3]; r[3] = frame[c];
            }
            // The curve runs between the two middle samples, two frames behind the input.
            if (++received < 3) return;
            for (; position < 1; position += step) {
                for (int c = 0; c < channels; c++) {
                    var r = recent[c];
                    double t = position;
                    double value = step == 1 ? r[1] : r[1] + .5 * t * (r[2] - r[0]
                            + t * (2 * r[0] - 5 * r[1] + 4 * r[2] - r[3] + t * (3 * (r[1] - r[2]) + r[3] - r[0])));
                    int sample = (int)Math.round(Clamp.value(value, -1, .99996) * 32768);
                    block[used++] = (byte)sample;
                    block[used++] = (byte)(sample >> 8);
                    if (used == block.length) flush();
                }
            }
            position -= 1;
        }

        private void flush() {
            try { file.write(block, 0, used); } catch (IOException ex) { failure = ex; }
            used = 0;
        }
        void finish() throws IOException {
            if (received > 0) { push(); push(); }
            flush();
            if (failure != null) throw failure;
        }
        @Override public void close() throws IOException { file.close(); }
    }

    static String[] id3(Path source) {
        String[] tags = {"", ""};
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(source)))) {
            byte[] head = in.readNBytes(10);
            if (head.length < 10 || head[0] != 'I' || head[1] != 'D' || head[2] != '3' || head[3] < 3) return tags;
            byte[] body = in.readNBytes(Math.min(syncsafe(head, 6), 1 << 20));
            for (int at = 0; at + 10 < body.length && body[at] != 0; ) {
                String id = new String(body, at, 4, StandardCharsets.ISO_8859_1);
                int size = head[3] == 4 ? syncsafe(body, at + 4) : (body[at + 4] & 0xff) << 24
                        | (body[at + 5] & 0xff) << 16 | (body[at + 6] & 0xff) << 8 | body[at + 7] & 0xff;
                if (size < 1 || size > body.length - at - 10) break;
                int slot = id.equals("TIT2") ? 0 : id.equals("TALB") ? 1 : -1;
                if (slot >= 0) {
                    Charset set = switch (body[at + 10]) {
                        case 1 -> StandardCharsets.UTF_16; case 2 -> StandardCharsets.UTF_16BE;
                        case 3 -> StandardCharsets.UTF_8; default -> StandardCharsets.ISO_8859_1;
                    };
                    tags[slot] = new String(body, at + 11, size - 1, set).replace("\0", "").strip();
                }
                at += 10 + size;
            }
        } catch (IOException ignored) {}
        return tags;
    }
    private static int syncsafe(byte[] b, int at) {
        return (b[at] & 0x7f) << 21 | (b[at + 1] & 0x7f) << 14 | (b[at + 2] & 0x7f) << 7 | b[at + 3] & 0x7f;
    }

    static String[] vorbisTags(Path source) {
        String[] tags = {"", ""};
        try (var in = Files.newInputStream(source)) {
            String text = new String(in.readNBytes(1 << 16), StandardCharsets.ISO_8859_1);
            int at = text.indexOf("\3vorbis");
            if (at < 0) return tags;
            at += 7;
            at += 4 + little(text, at);
            int count = little(text, at);
            at += 4;
            for (int i = 0; i < count && at + 4 < text.length(); i++) {
                int size = little(text, at);
                if (size < 0 || size > text.length() - at - 4) break;
                String entry = new String(text.substring(at + 4, at + 4 + size).getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
                String key = entry.toLowerCase(Locale.ROOT);
                if (key.startsWith("title=")) tags[0] = entry.substring(6).strip();
                if (key.startsWith("album=")) tags[1] = entry.substring(6).strip();
                at += 4 + size;
            }
        } catch (IOException | IndexOutOfBoundsException ignored) {}
        return tags;
    }
    private static int little(String s, int at) {
        return s.charAt(at) | s.charAt(at + 1) << 8 | s.charAt(at + 2) << 16 | s.charAt(at + 3) << 24;
    }
}
