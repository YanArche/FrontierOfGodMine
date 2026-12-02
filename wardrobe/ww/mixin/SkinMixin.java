package ww.mixin;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ww.Client;
@Mixin(value=PlayerInfo.class,remap=false)
abstract class SkinMixin {
    @Inject(method="getSkin",at=@At("RETURN"),cancellable=true)
    private void wardrobeSkin(CallbackInfoReturnable<PlayerSkin> out){
        var p=(PlayerInfo)(Object)this;
        var look=Client.lookup(p.getProfile().getName());
        if(look!=null&&look.skin()!=null){
            var original=out.getReturnValue();
            out.setReturnValue(new PlayerSkin(look.skin(),null,look.cape().isEmpty()?original.capeTexture():null,
                original.elytraTexture(),look.slim()?PlayerSkin.Model.SLIM:PlayerSkin.Model.WIDE,false));
        }
    }
}
