package ww.economy;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
@Mod(value="frontier_activity_client",dist=Dist.CLIENT)
public final class ClientMovementIntent {
 private int cooldown; private boolean sentActive; private float yaw,pitch; private boolean initialized;
 public ClientMovementIntent(IEventBus modBus){
  modBus.addListener(this::payloads);
  NeoForge.EVENT_BUS.register(this);
 }
 private void payloads(RegisterPayloadHandlersEvent e){
  e.registrar("2").optional().playToServer(MovementIntent.TYPE,MovementIntent.CODEC,(message,context)->{});
 }
 @SubscribeEvent public void onTick(ClientTickEvent.Post e){
  if(cooldown>0)cooldown--;
  var mc=Minecraft.getInstance();var p=mc.player;var c=mc.getConnection();
  if(p==null||c==null||!c.hasChannel(MovementIntent.TYPE)){sentActive=false;initialized=false;return;}
  boolean focused=mc.screen==null&&mc.isWindowActive()&&p.isAlive()&&!p.isSpectator()&&!p.isPassenger();
  var o=mc.options;
  boolean look=initialized&&(Math.abs(Math.IEEEremainder(p.getYRot()-yaw,360.0))>0.1||Math.abs(p.getXRot()-pitch)>0.1);
  yaw=p.getYRot();pitch=p.getXRot();initialized=true;
  boolean active=focused&&(look||o.keyUp.isDown()||o.keyDown.isDown()||o.keyLeft.isDown()||o.keyRight.isDown()||o.keyJump.isDown()||o.keyAttack.isDown()||o.keyUse.isDown());
  if(active&&(!sentActive||cooldown==0)){cooldown=10;PacketDistributor.sendToServer(new MovementIntent(true));sentActive=true;}
  else if(!focused&&sentActive){PacketDistributor.sendToServer(new MovementIntent(false));sentActive=false;cooldown=0;}
 }
}
