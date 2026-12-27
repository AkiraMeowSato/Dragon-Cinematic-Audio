package personal.dragonaudio.mixin;

import net.magister.bookofdragons.network.message.ClientPacketHandler;
import net.magister.bookofdragons.network.message.StripLineMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import personal.dragonaudio.CooldownHud;

@Mixin(value = ClientPacketHandler.class, remap = false)
abstract class AbilityNoticeHook {
    @Inject(method = "handleStripLine", at = @At("RETURN"))
    private static void dca$notice(StripLineMessage.Text text, CallbackInfo ci) {
        if (text.args().size() == 1) CooldownHud.notice(text.key(), text.args().get(0).plain().getString());
    }
}
