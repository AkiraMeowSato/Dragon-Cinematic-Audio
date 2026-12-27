package personal.dragonaudio.mixin;

import net.magister.bookofdragons.client.sound.DragonSoundClientHelper;
import net.magister.bookofdragons.entity.custom.dragon.WhistleModule;
import net.magister.liberanimalium.sound.client.SoundClientHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import personal.dragonaudio.DragonClient;

@Mixin(value = DragonSoundClientHelper.class, remap = false)
abstract class RiderDiveHook {
    @Inject(method = "tickNightfuryDiveSounds", at = @At("HEAD"), cancellable = true)
    private static void dca$riderDive(LivingEntity dragon, WhistleModule.Whistle whistle, CallbackInfo callback) {
        if (!DragonClient.managesDive(dragon)) return;
        if (whistle.getDiveStartSoundTicks() > 0 || whistle.getContinuousDiveTicks() > 0) {
            SoundClientHelper.stopDiveStartSound(dragon);
            SoundClientHelper.stopDiveLoopSound(dragon);
            whistle.setDiveStartSoundTicks(0);
            whistle.setContinuousDiveTicks(0);
        }
        callback.cancel();
    }
}
