package ww.android.voice.mixin;
import ww.android.voice.AndroidCaptureSamples;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "de.maxhenkel.voicechat.voice.client.microphone.ALMicrophone", remap = false)
abstract class AndroidOpenALCaptureMixin {
    @Shadow
    private static boolean useStereoWorkaround() {
        throw new AssertionError("Mixin shadow");
    }

    @Redirect(method = "open()V", at = @At(value = "INVOKE",
              target = "Lde/maxhenkel/voicechat/voice/client/microphone/ALMicrophone;useStereoWorkaround()Z"),
              require = 1, remap = false)
    private boolean woidwatchCaptureIsStereo() {
        return !Boolean.getBoolean("woidwatch.android") && useStereoWorkaround();
    }

    @ModifyArg(method = "tryOpenMic(Ljava/lang/String;)J", at = @At(value = "INVOKE",
               target = "Lorg/lwjgl/openal/ALC11;alcCaptureOpenDevice(Ljava/lang/CharSequence;III)J"),
               index = 2, require = 1, remap = false)
    private int woidwatchCaptureFormat(int original) {
        // Android OpenSL recording supports mono PCM16, not the mod's float capture format.
        return Boolean.getBoolean("woidwatch.android") ? AL10.AL_FORMAT_MONO16 : original;
    }

    @Redirect(method = {"read()[S", "stop()V"}, at = @At(value = "INVOKE",
              target = "Lorg/lwjgl/openal/ALC11;alcCaptureSamples(J[FI)V"),
              require = 2, remap = false)
    private void woidwatchReadCapture(long device, float[] destination, int frames) {
        if (!Boolean.getBoolean("woidwatch.android")) {
            ALC11.alcCaptureSamples(device, destination, frames);
            return;
        }
        // Keep the upstream float pipeline unchanged; change only the device-facing format.
        AndroidCaptureSamples.validate(destination, frames);
        if (frames == 0) return;
        // Fresh zeroed storage avoids replaying any stale mic data if a device read fails.
        short[] samples = new short[frames];
        ALC11.alcCaptureSamples(device, samples, frames);
        AndroidCaptureSamples.pcm16ToFloat(samples, destination);
    }
}
