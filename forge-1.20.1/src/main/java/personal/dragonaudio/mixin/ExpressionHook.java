package personal.dragonaudio.mixin;

import net.magister.liberanimalium.core.client.ClientBodies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import personal.dragonaudio.DragonClient;

@Mixin(value = ClientBodies.class, remap = false)
abstract class ExpressionHook {
    @Inject(method = "moment", at = @At("RETURN"))
    private static void dca$observe(int entity, String key, CallbackInfo ci) { DragonClient.expression(entity, key); }
}
