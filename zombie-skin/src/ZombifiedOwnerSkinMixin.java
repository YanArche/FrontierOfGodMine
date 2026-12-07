package ww.frontier.zombieskin.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ww.frontier.zombieskin.FrontierOwnerSkin;

@Mixin(targets="net.petemc.zombifiedplayer.client.render.ZombifiedPlayerRenderer",remap=false)
abstract class ZombifiedOwnerSkinMixin {
    @Inject(method="skinOf(Lnet/petemc/zombifiedplayer/entity/ZombifiedPlayerEntity;)Lnet/petemc/zombifiedplayer/client/render/ZombifiedPlayerRenderer$Skin;",
            at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private static void frontierOwnerSkin(@Coerce Object zombie, CallbackInfoReturnable<Object> info) {
        Object skin = FrontierOwnerSkin.rendererSkin(zombie);
        if (skin != null) info.setReturnValue(skin);
    }
}
