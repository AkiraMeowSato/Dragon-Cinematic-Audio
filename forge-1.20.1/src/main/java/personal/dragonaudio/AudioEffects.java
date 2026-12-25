package personal.dragonaudio;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.util.RandomSource;

final class AudioEffects {
    private AudioEffects() {}

    static boolean lightningStarted(int previous, int remaining) {
        // A first observation cannot distinguish activation from joining mid-cooldown.
        return previous >= 0 && remaining > previous;
    }

    static double passGain(double speed, double distance) {
        double pace = Clamp.value((speed - .52) / .8, 0, 1);
        double closeness = Clamp.value(1 - distance / 27, 0, 1);
        return pace * closeness * closeness;
    }

    static int impactDelayTicks(double distance) {
        // Keep the near field immediate. Beyond it, let the wave travel four blocks per tick.
        return Clamp.value((int)Math.ceil((distance - 12) / 4), 0, 15);
    }

    static double sprayStrength(double speed, double clearance) {
        if (clearance < -.55 || clearance > 1.6) return 0;
        return Clamp.value((speed - .18) / .75, 0, 1) * Clamp.value(1 - Math.max(clearance, 0) / 1.6, 0, 1);
    }

    static double impactClarity(double distance) {
        return Clamp.value(1 - distance / 56, .12, 1);
    }

    static double skimIntensity(double horizontalSpeed, double clearance) {
        if (clearance < 0 || clearance >= 8) return 0;
        double speed = Clamp.value((horizontalSpeed - .14) / .85, 0, 1);
        double proximity = 1 - clearance / 8;
        return Math.sqrt(speed) * proximity;
    }

    static String available(String event) {
        if (event == null) return null;
        var sound = Minecraft.getInstance().getSoundManager().getSoundEvent(new ResourceLocation(event));
        return sound != null && sound.getSound(RandomSource.create()) != SoundManager.EMPTY_SOUND ? event : null;
    }
}
