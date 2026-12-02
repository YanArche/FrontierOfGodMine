package ww.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ww.Client;

@Mixin(value=PlayerTabOverlay.class, remap=false)
abstract class TabAppearanceMixin {
    @Inject(method="getNameForDisplay", at=@At("RETURN"), cancellable=true)
    private void addTitle(PlayerInfo info, CallbackInfoReturnable<Component> result) {
        result.setReturnValue(Client.decorate(result.getReturnValue(),info.getProfile().getName(),false));
    }
}
