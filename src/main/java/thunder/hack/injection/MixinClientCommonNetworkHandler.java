package thunder.hack.injection;

import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.DisconnectionInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thunder.hack.core.Managers;

@Mixin(ClientCommonNetworkHandler.class)
public abstract class MixinClientCommonNetworkHandler {
    @Inject(method = "onDisconnected", at = @At("HEAD"))
    private void onDisconnectedHook(DisconnectionInfo info, CallbackInfo ci) {
        Managers.MODULE.onLogout();
    }
}
