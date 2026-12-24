package thunder.hack.injection;

import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thunder.hack.ThunderHack;
import thunder.hack.events.impl.EventKeyboardInput;
import thunder.hack.features.modules.Module;

@Mixin(KeyboardInput.class)
public class MixinKeyboardInput {
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/input/Input;sneaking:Z", shift = At.Shift.AFTER), cancellable = true)
    private void onSneak(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (Module.fullNullCheck()) return;
        EventKeyboardInput event = new EventKeyboardInput();
        ThunderHack.EVENT_BUS.post(event);
        if (event.getSneakingOverride() != null) {
            ((Input) (Object) this).sneaking = event.getSneakingOverride();
        }
        if (event.isCancelled()) ci.cancel();
    }
}