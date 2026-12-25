package personal.dragonaudio.mixin;

import net.magister.liberanimalium.network.ControlMessageSecondaryAbility;
import net.magister.liberanimalium.network.FaunaNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import personal.dragonaudio.CooldownHud;

@Mixin(value = FaunaNetwork.class, remap = false)
abstract class AbilityRequestHook {
    @Inject(method = "sendToServer", at = @At("RETURN"))
    private static void dca$sent(Object message, CallbackInfo ci) {
        if (message instanceof ControlMessageSecondaryAbility) CooldownHud.requested();
    }
}
