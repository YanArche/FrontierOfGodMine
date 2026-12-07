package ww.android.controls.mixin;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ww.android.gui.ContainerGuiFit;

@Mixin(value=Window.class,remap=false)
abstract class FitAndroidContainerWindowMixin {
    @ModifyVariable(method="setGuiScale(D)V",at=@At("HEAD"),argsOnly=true,ordinal=0,require=1,remap=false)
    private double woidwatchFitActiveContainer(double vanilla) {
        if(!Boolean.getBoolean("woidwatch.android"))return vanilla;
        Minecraft mc=Minecraft.getInstance();
        if(mc==null||!(mc.screen instanceof ContainerDimensionsAccessor))return vanilla;
        Window window=(Window)(Object)this;
        ContainerDimensionsAccessor box=(ContainerDimensionsAccessor)mc.screen;
        return ContainerGuiFit.scale(vanilla,window.getWidth(),window.getHeight(),
                box.woidwatchImageWidth(),box.woidwatchImageHeight());
    }
}
