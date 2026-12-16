package personal.dragonaudio.mixin;
import personal.dragonaudio.DragonClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ParticleHook {
    @Inject(method="handleParticleEvent",at=@At("RETURN"))
    private void dca$impact(ClientboundLevelParticlesPacket packet,CallbackInfo ci){DragonClient.impact(packet);}
}
