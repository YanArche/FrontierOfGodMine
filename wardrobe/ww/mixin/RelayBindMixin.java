package ww.mixin;

import java.net.InetAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.server.LanServerPinger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import ww.WorldRelay;

@Mixin(value=IntegratedServer.class,remap=false)
abstract class RelayBindMixin {
    @ModifyArg(method="publishServer",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/network/ServerConnectionListener;startTcpServerListener(Ljava/net/InetAddress;I)V"),
        index=0)
    private InetAddress woidwatchLoopback(InetAddress address){
        return WorldRelay.loopbackOnly((IntegratedServer)(Object)this)?InetAddress.getLoopbackAddress():address;
    }

    @Redirect(method="publishServer",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/server/LanServerPinger;start()V"))
    private void woidwatchSuppressRelayAnnouncement(LanServerPinger pinger){
        if(!WorldRelay.loopbackOnly((IntegratedServer)(Object)this))pinger.start();
    }
}
