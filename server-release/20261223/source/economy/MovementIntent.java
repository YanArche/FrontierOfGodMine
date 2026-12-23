package ww.economy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
record MovementIntent(boolean active) implements CustomPacketPayload {
 static final Type<MovementIntent> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("frontier_economy","movement_intent_v2"));
 static final StreamCodec<RegistryFriendlyByteBuf,MovementIntent> CODEC=StreamCodec.of((buf,msg)->buf.writeBoolean(msg.active()),buf->new MovementIntent(buf.readBoolean()));
 public Type<MovementIntent> type(){return TYPE;}
}