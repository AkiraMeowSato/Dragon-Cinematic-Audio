package personal.dragonaudio.mixin;

import net.magister.liberanimalium.chassis.FaunaBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets="net.magister.liberanimalium.sound.client.SoundClientHelper$FollowingVoice",remap=false)
public interface FollowingVoiceAccess {
    @Accessor("body") FaunaBase dca$body();
}