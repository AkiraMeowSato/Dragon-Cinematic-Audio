package personal.dragonaudio.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.Util;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import personal.dragonaudio.TonedSound;

/** Builds a recoloured copy of a sound the first time a dragon needs it. The vanilla cache owns and frees it. */
@Mixin(SoundBufferLibrary.class)
abstract class ToneBufferHook {
    @Shadow @Final private ResourceProvider resourceManager;
    @Shadow @Final private Map<ResourceLocation, CompletableFuture<SoundBuffer>> cache;

    @Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
    private void dca$toned(ResourceLocation path, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> result) {
        var request = TonedSound.parse(path);
        if (request == null) return;
        var buffer = cache.get(path);
        if (buffer == null) {
            buffer = CompletableFuture.supplyAsync(() -> {
                try (var in = new JOrbisAudioStream(resourceManager.open(request.original()))) {
                    var pcm = in.readAll();
                    request.shape(pcm, in.getFormat());
                    return new SoundBuffer(pcm, in.getFormat());
                } catch (IOException ex) { throw new CompletionException(ex); }
            }, Util.nonCriticalIoPool());
            cache.put(path, buffer);
        }
        result.setReturnValue(buffer);
    }
}
