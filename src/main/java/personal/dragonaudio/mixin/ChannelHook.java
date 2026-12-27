package personal.dragonaudio.mixin;

import net.magister.liberanimalium.sound.client.SoundClientHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import personal.dragonaudio.DragonClient;

/** Breath and ability sounds are held for as long as the attack lasts. A replaced one is held by this mod instead. */
@Mixin(value = SoundClientHelper.class, remap = false)
abstract class ChannelHook {
    @ModifyVariable(method = "breathChannel", at = @At("HEAD"), argsOnly = true)
    private static boolean dca$breath(boolean on, LivingEntity entity) { return DragonClient.keepsChannel(entity, "breath_loop", on); }
    @ModifyVariable(method = "abilityChannel", at = @At("HEAD"), argsOnly = true)
    private static boolean dca$ability(boolean on, LivingEntity entity) { return DragonClient.keepsChannel(entity, "ability_loop", on); }
}
