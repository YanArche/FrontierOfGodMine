package ww.android.controls.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ww.android.controls.TouchWheel;

@Mixin(value = KeyboardHandler.class, remap = false)
abstract class WheelSignalMixin {
    @Inject(method = "keyPress(JIIII)V", at = @At("HEAD"), cancellable = true, require = 1, remap = false)
    private void woidwatchTouchWheelSignal(long window, int key, int scan, int action, int modifiers, CallbackInfo ci) {
        if (!Boolean.getBoolean("woidwatch.android") || !TouchWheel.isSignal(key, scan)) return;
        // Consume our synthetic signal before vanilla or any actual key mapping can see it.
        ci.cancel();
        Minecraft mc = Minecraft.getInstance();
        if (action == TouchWheel.PRESS && mc.player != null && mc.screen == null
                && mc.getWindow().getWindow() == window) TouchWheel.request();
    }
}
