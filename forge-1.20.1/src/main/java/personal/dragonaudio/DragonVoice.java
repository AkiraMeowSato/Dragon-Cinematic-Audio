package personal.dragonaudio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.UUID;

/** Gives every dragon its own lasting voice. The entity UUID decides it, so all players hear the same dragon. */
final class DragonVoice {
    enum Tone { PLAIN, DARK, BRIGHT, HUSKY }
    record Timbre(String name, double pitch, Tone tone) {}

    static final List<Timbre> ALL = List.of(
            new Timbre("Classic", 1, Tone.PLAIN), new Timbre("Deep", .90, Tone.DARK),
            new Timbre("Bright", 1.09, Tone.BRIGHT), new Timbre("Husky", .95, Tone.HUSKY),
            new Timbre("Gentle", 1.04, Tone.DARK), new Timbre("Keen", 1.06, Tone.BRIGHT));

    private DragonVoice() {}

    private static long seed(UUID id) {
        long mixed = (id.getMostSignificantBits() ^ id.getLeastSignificantBits()) * 0x9E3779B97F4A7C15L;
        return mixed ^ mixed >>> 32;
    }

    static Timbre of(UUID id) { return ALL.get((int)Long.remainderUnsigned(seed(id), ALL.size())); }

    static float pitch(UUID id, double variety) {
        double personal = 1 + ((seed(id) >>> 16 & 0xff) / 255.0 - .5) * .05;
        return (float)(1 + (of(id).pitch() * personal - 1) * variety);
    }

    static Tone tone(UUID id, double variety) { return variety < .25 ? Tone.PLAIN : of(id).tone(); }

    /** Shapes little-endian 16-bit PCM in place. State carries over, so streams can be filtered in pieces. */
    static final class Filter {
        private final Tone tone;
        private final int channels;
        private final double blend, flutter;
        private final double[] low;
        private long sample;

        Filter(Tone tone, int channels, float rate) {
            this.tone = tone;
            this.channels = channels;
            blend = 1 - Math.exp(-2 * Math.PI * 1100 / rate);
            flutter = 2 * Math.PI * 31 / rate;
            low = new double[channels];
        }

        void apply(ByteBuffer pcm) {
            if (tone == Tone.PLAIN) return;
            var data = pcm.duplicate().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            for (int i = 0; i < data.limit(); i++, sample++) {
                int channel = (int)(sample % channels);
                double in = data.get(i) / 32768.0;
                double body = low[channel] += blend * (in - low[channel]);
                double edge = in - body;
                double out = switch (tone) {
                    case DARK -> body * 1.12 + edge * .48;
                    case BRIGHT -> body * .74 + edge * 1.30;
                    default -> Math.tanh((body * 1.05 + edge * .85) * 1.6) / 1.35
                            * (.86 + .14 * Math.sin(sample / channels * flutter));
                };
                data.put(i, (short)Math.round(Clamp.value(out, -1, .99996) * 32768));
            }
        }
    }
}
