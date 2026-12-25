package personal.dragonaudio.mixin;

import net.magister.bookofdragons.client.sound.DragonSoundClientHelper;
import net.magister.bookofdragons.entity.custom.dragon.NightfuryEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import personal.dragonaudio.DragonClient;

@Mixin(value = DragonSoundClientHelper.class, remap = false)
abstract class RiderDiveHook {
    @Inject(method = "tickNightfuryDiveSounds", at = @At("HEAD"), cancellable = true)
    private static void dca$riderDive(NightfuryEntity dragon, CallbackInfo callback) {
        if (!DragonClient.managesDive(dragon)) return;
        if (dragon.getDiveStartSoundTicks()>0 || dragon.getContinuousDiveTicks()>0) {
            net.magister.liberanimalium.sound.client.SoundClientHelper.stopDiveStartSound(dragon);
            net.magister.liberanimalium.sound.client.SoundClientHelper.stopDiveLoopSound(dragon);
            dragon.setDiveStartSoundTicks(0);
            dragon.setContinuousDiveTicks(0);
        }
        callback.cancel();
    }
}
