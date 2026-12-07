package ww.android.controls.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ww.android.controls.TouchPtt;

@Mixin(value = KeyboardHandler.class, remap = false)
abstract class PttSignalMixin {
    @Inject(method = "keyPress(JIIII)V", at = @At("HEAD"), cancellable = true, require = 1, remap = false)
    private void woidwatchPttSignal(long window, int key, int scan, int action, int modifiers, CallbackInfo ci) {
        if (!Boolean.getBoolean("woidwatch.android") || key != -1 || scan != 0x574F4B) return;
        ci.cancel();
        Minecraft mc = Minecraft.getInstance();
        TouchPtt.update(action == 1 && mc.getWindow().getWindow() == window && mc.isWindowActive()
                && mc.screen == null && mc.getOverlay() == null && mc.player != null
                && mc.level != null && mc.getConnection() != null, System.nanoTime());
    }
}
