package ww.android.controls.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ww.android.controls.TouchWheel;
import xyz.cahbyben.simplerkeybinds.RadialMenuHud;
import xyz.cahbyben.simplerkeybinds.RadialMenuScreen;
import xyz.cahbyben.simplerkeybinds.Simplerkeybinds;

@Mixin(value = RadialMenuScreen.class, remap = false)
abstract class ActualWheelTouchMixin extends Screen implements TouchWheel.ScreenMode {
    @Shadow @Final private RadialMenuHud hud;
    @Unique private boolean woidwatchTouchMode;

    protected ActualWheelTouchMixin(Component title) { super(title); }

    @Override public void woidwatchEnableTouch() { woidwatchTouchMode = true; }

    @Inject(method = "render", at = @At("TAIL"), require = 1, remap = false)
    private void woidwatchDrawArrows(GuiGraphics graphics, int x, int y, float dt, CallbackInfo ci) {
        if (!woidwatchTouchMode) return;
        woidwatchDrawArrow(graphics, TouchWheel.arrow(width, height, false), false, x, y);
        woidwatchDrawArrow(graphics, TouchWheel.arrow(width, height, true), true, x, y);
    }

    @Unique private void woidwatchDrawArrow(GuiGraphics g, TouchWheel.Rect r, boolean next, int mouseX, int mouseY) {
        g.fill(r.x(), r.y(), r.x() + r.width(), r.y() + r.height(),
                r.hit(mouseX, mouseY) ? 0xE6334F69 : 0xD91B2A38);
        String label = r.width() >= 48
                ? Component.translatable(next ? "woidwatch.wheel.next" : "woidwatch.wheel.previous").getString()
                : (next ? ">" : "<");
        g.drawCenteredString(Minecraft.getInstance().font, label, r.x() + r.width()/2,
                r.y() + (r.height()-8)/2, 0xFFFFFF);
    }

    @Inject(method = "mouseClicked(DDI)Z", at = @At("HEAD"), require = 1, cancellable = true, remap = false)
    private void woidwatchTapArrow(double x, double y, int key, CallbackInfoReturnable<Boolean> cir) {
        if (!woidwatchTouchMode || key != 0) return;
        if (TouchWheel.arrow(width, height, false).hit(x,y)) {
            hud.step(-1);
            cir.setReturnValue(true);
        } else if (TouchWheel.arrow(width, height, true).hit(x,y)) {
            hud.step(1);
            cir.setReturnValue(true);
        }
        // Every segment tap is still interpreted by the original RadialMenuScreen.fire.
    }

    @Inject(method = "keyReleased(III)Z", at = @At("HEAD"), require = 1, cancellable = true, remap = false)
    private void woidwatchIgnorePhysicalWheelRelease(int key, int scan, int mods, CallbackInfoReturnable<Boolean> cir) {
        if (woidwatchTouchMode && Simplerkeybinds.openMenuKey.matches(key, scan)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased(DDI)Z", at = @At("HEAD"), require = 1, cancellable = true, remap = false)
    private void woidwatchIgnorePhysicalWheelMouseRelease(double x, double y, int key, CallbackInfoReturnable<Boolean> cir) {
        if (woidwatchTouchMode && Simplerkeybinds.openMenuKey.matchesMouse(key)) cir.setReturnValue(true);
    }
}
