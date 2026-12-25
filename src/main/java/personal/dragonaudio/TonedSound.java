package personal.dragonaudio;

import java.nio.ByteBuffer;
import java.util.Locale;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantFloat;

/** Names a recoloured copy of an installed sound, e.g. sounds/tone/dark/bookofdragons/gronckle_idle.ogg. */
public record TonedSound(ResourceLocation original, String tone) {
    private static final String NAMESPACE = "dragon_cinematic_audio", PREFIX = "sounds/tone/";

    public static TonedSound parse(ResourceLocation path) {
        if (!path.getNamespace().equals(NAMESPACE) || !path.getPath().startsWith(PREFIX)) return null;
        String[] parts = path.getPath().substring(PREFIX.length()).split("/", 3);
        return parts.length < 3 ? null
                : new TonedSound(ResourceLocation.fromNamespaceAndPath(parts[1], "sounds/" + parts[2]), parts[0]);
    }

    public void shape(ByteBuffer pcm, AudioFormat format) {
        new DragonVoice.Filter(DragonVoice.Tone.valueOf(tone.toUpperCase(Locale.ROOT)), format.getChannels(), format.getSampleRate()).apply(pcm);
    }

    /** Copies a sound with a new tone or reach. "Measured" means the caller already applied its volume and pitch. */
    static Sound adapt(Sound sound, DragonVoice.Tone tone, float reach, boolean measured) {
        if (sound.getType() != Sound.Type.FILE) return sound;
        var at = sound.getLocation();
        if (tone != DragonVoice.Tone.PLAIN && !sound.shouldStream())
            at = ResourceLocation.fromNamespaceAndPath(NAMESPACE,
                    "tone/" + tone.name().toLowerCase(Locale.ROOT) + "/" + at.getNamespace() + "/" + at.getPath());
        return new Sound(at, measured ? ConstantFloat.of(1) : sound.getVolume(), measured ? ConstantFloat.of(1) : sound.getPitch(),
                sound.getWeight(), Sound.Type.FILE, sound.shouldStream(), false, Math.round(sound.getAttenuationDistance() * reach));
    }
}
