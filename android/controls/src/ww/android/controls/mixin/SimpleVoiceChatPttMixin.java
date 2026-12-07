package ww.android.controls.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ww.android.controls.TouchPtt;

@Mixin(targets = "de.maxhenkel.voicechat.voice.client.PTTKeyHandler", remap = false)
abstract class SimpleVoiceChatPttMixin {
    @Inject(method = {"isPTTDown()Z", "isAnyDown()Z"}, at = @At("RETURN"),
        cancellable = true, require = 2, remap = false)
    private void woidwatchTouchPtt(CallbackInfoReturnable<Boolean> ci) {
        // Add an independent input without ever changing the original key/whisper state.
        if (TouchPtt.held()) ci.setReturnValue(true);
    }
}
