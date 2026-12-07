package ww.android.controls.mixin;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ww.android.controls.TouchWheel;
import xyz.cahbyben.simplerkeybinds.RadialMenuHud;
import xyz.cahbyben.simplerkeybinds.RadialMenuScreen;
import xyz.cahbyben.simplerkeybinds.Simplerkeybinds;

@Mixin(value = Simplerkeybinds.class, remap = false)
abstract class OpenActualWheelMixin {
    @Shadow private RadialMenuHud hud;

    @Inject(method = "onClientTick", at = @At("RETURN"), require = 1, remap = false)
    private void woidwatchOpenActualWheel(ClientTickEvent.Post event, CallbackInfo ci) {
        if (!TouchWheel.consume()) return;
        Minecraft mc = Minecraft.getInstance();
        if (hud == null || mc.player == null || mc.screen != null) return;
        RadialMenuScreen wheel = new RadialMenuScreen(hud); // The actual Frontier screen and active wheel/config.
        ((TouchWheel.ScreenMode)(Object)wheel).woidwatchEnableTouch();
        mc.setScreen(wheel);
    }
}
