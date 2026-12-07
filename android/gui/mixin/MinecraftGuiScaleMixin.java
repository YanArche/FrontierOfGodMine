package ww.android.controls.mixin;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ww.android.gui.GameGuiScale;

@Mixin(value = Minecraft.class, remap = false)
abstract class MinecraftGuiScaleMixin {
    @Shadow @Final public Options options;
    @Shadow public abstract Window getWindow();
    @Shadow public abstract boolean isEnforceUnicode();

    @ModifyArg(method = "resizeDisplay()V", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/platform/Window;setGuiScale(D)V"),
        index = 0, require = 1, remap = false)
    private double applyTouchGuiScale(double stock) {
        if (!Boolean.getBoolean("woidwatch.android")) return stock;
        Window window = getWindow();
        return GameGuiScale.adjusted(window.getWidth(), window.getHeight(),
                options.guiScale().get(), isEnforceUnicode(), stock);
    }
}
