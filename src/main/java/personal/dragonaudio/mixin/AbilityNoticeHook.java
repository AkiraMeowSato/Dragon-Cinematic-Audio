package personal.dragonaudio.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import personal.dragonaudio.CooldownHud;

@Mixin(Gui.class)
abstract class AbilityNoticeHook {
    @Inject(method = "setOverlayMessage", at = @At("RETURN"))
    private void dca$notice(Component message, boolean animateColor, CallbackInfo ci) {
        CooldownHud.notice(message);
    }
}
