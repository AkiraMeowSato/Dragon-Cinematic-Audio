package personal.dragonaudio;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkConstants;

@Mod(ForgeEntrypoint.MOD_ID)
public final class ForgeEntrypoint {
    public static final String MOD_ID = "dragon_cinematic_audio";

    public ForgeEntrypoint(FMLJavaModLoadingContext context) {
        context.registerExtensionPoint(net.minecraftforge.fml.IExtensionPoint.DisplayTest.class,
                () -> new net.minecraftforge.fml.IExtensionPoint.DisplayTest(
                        () -> NetworkConstants.IGNORESERVERONLY, (remote, server) -> true));
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                new DragonClient(context.getModEventBus(), context.getContainer()));
    }
}
