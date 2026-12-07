package ww.android.controls.mixin;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ww.android.gui.GameGuiScale;

@Mixin(value=Minecraft.class,remap=false)
abstract class FitAndroidContainerTransitionMixin {
    @Unique private boolean woidwatchHadContainer;

    @Inject(method="setScreen(Lnet/minecraft/client/gui/screens/Screen;)V",
       at=@At(value="FIELD", target="Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;",
              opcode=Opcodes.PUTFIELD, shift=At.Shift.AFTER),require=1,remap=false)
    private void woidwatchResizeBeforeContainerInit(Screen incoming,CallbackInfo ci) {
        if(!Boolean.getBoolean("woidwatch.android"))return;
        Minecraft mc=(Minecraft)(Object)this;
        boolean next=mc.screen instanceof AbstractContainerScreen<?>;
        boolean update=next||woidwatchHadContainer;
        woidwatchHadContainer=next;
        if(!update||mc.options==null||mc.getWindow()==null)return;
        Window window=mc.getWindow();
        int requested=mc.options.guiScale().get();
        boolean unicode=mc.isEnforceUnicode();
        window.setGuiScale(GameGuiScale.adjusted(window.getWidth(),window.getHeight(),requested,unicode,
              window.calculateScale(requested,unicode)));
    }
}
