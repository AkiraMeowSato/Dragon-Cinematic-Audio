package personal.dragonaudio.mixin;
import personal.dragonaudio.DragonClient;
import net.magister.liberanimalium.anim.ExpressionEventClient;
import net.magister.liberanimalium.network.FaunaExpressionEventMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ExpressionEventClient.class,remap=false)
abstract class ExpressionHook {
    @Inject(method="accept",at=@At("RETURN"))
    private static void dca$observe(FaunaExpressionEventMessage message,CallbackInfo ci){DragonClient.expression(message);}
}
