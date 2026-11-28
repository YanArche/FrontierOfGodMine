package ww.mixin;

import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.net.InetAddress;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ww.WorldRelay;

@Mixin(targets="net.minecraft.server.network.ServerLoginPacketListenerImpl$1",remap=false)
abstract class RelayLoginMixin {
    @Redirect(method="run",at=@At(value="INVOKE",
        target="Lcom/mojang/authlib/minecraft/MinecraftSessionService;hasJoinedServer(Ljava/lang/String;Ljava/lang/String;Ljava/net/InetAddress;)Lcom/mojang/authlib/yggdrasil/ProfileResult;"))
    private ProfileResult woidwatchVerify(MinecraftSessionService service,String name,String challenge,InetAddress address)
        throws AuthenticationUnavailableException {
        if(WorldRelay.hasLoopbackWorld())return WorldRelay.verify(name,challenge);
        return service.hasJoinedServer(name,challenge,address);
    }

    // Vanilla opens an integrated server to unverified profiles if auth fails.
    @Redirect(method="run",at=@At(value="INVOKE",target="Lnet/minecraft/server/MinecraftServer;isSingleplayer()Z"),
        require=2)
    private boolean woidwatchFailClosed(MinecraftServer server){
        return !WorldRelay.loopbackOnly(server)&&server.isSingleplayer();
    }
}
