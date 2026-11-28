package ww;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.Items;

final class Wearables extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
    private static final Map<String,Float> HAT_HEIGHTS=Map.of("hood",.30f,"mushroom",.37f,"top_hat",.49f);
    private static final Map<String,ResourceLocation> CAPES=Map.of(
        "cape_1",texture("cape_1"),"cape_2",texture("cape_2"),"cape_3",texture("cape_3"),"cape_4",texture("cape_4"));

    Wearables(PlayerRenderer renderer){super(renderer);}

    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,
        float limb,float movement,float tick,float age,float yaw,float pitch){
        if(player.isInvisible()||player.isSpectator())return;
        Client.Look look=Client.lookup(player);
        if(look==null)return;
        renderOutfit(getParentModel(),pose,buffers,light,look,
            player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),
            player.isModelPartShown(PlayerModelPart.CAPE)&&!player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA),
            !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),limb,movement);
    }

    static void renderOutfit(PlayerModel<AbstractClientPlayer> model,PoseStack pose,MultiBufferSource buffers,
        int light,Client.Look look,boolean showHat,boolean showCape,boolean chestArmor,float limb,float movement){
        Float hatHeight=HAT_HEIGHTS.get(look.hat());
        if(hatHeight!=null&&showHat){
            pose.pushPose();
            try{
                model.head.translateAndRotate(pose);
                pose.translate(0,-.37,-.265);
                VertexConsumer vertices=buffers.getBuffer(RenderType.entityCutoutNoCull(texture(look.hat())));
                quad(pose.last(),vertices,light,.34f,-hatHeight,.08f);
                pose.translate(0,0,.53);
                pose.mulPose(Axis.YP.rotationDegrees(180));
                quad(pose.last(),vertices,light,.34f,-hatHeight,.08f);
            }finally{pose.popPose();}
        }
        ResourceLocation cape=CAPES.get(look.cape());
        if(cape!=null&&showCape){
            pose.pushPose();
            try{
                model.body.translateAndRotate(pose);
                pose.translate(0,.06,chestArmor?.25:.17);
                pose.mulPose(Axis.XP.rotationDegrees(8+Math.min(1,movement)*25+
                    (float)Math.sin(limb*.75f)*Math.min(1,movement)*8));
                VertexConsumer vertices=buffers.getBuffer(RenderType.entityCutoutNoCull(cape));
                quad(pose.last(),vertices,light,.32f,0,1.01f);
            }finally{pose.popPose();}
        }
    }

    private static ResourceLocation texture(String item){
        return ResourceLocation.fromNamespaceAndPath("woidwatch_wardrobe","textures/wearables/"+item+".png");
    }

    private static void quad(PoseStack.Pose pose,VertexConsumer vertices,int light,float width,float top,float bottom){
        vertex(pose,vertices,light,-width,top,0,0);
        vertex(pose,vertices,light,-width,bottom,0,1);
        vertex(pose,vertices,light,width,bottom,1,1);
        vertex(pose,vertices,light,width,top,1,0);
    }

    private static void vertex(PoseStack.Pose pose,VertexConsumer vertices,int light,float x,float y,float u,float v){
        vertices.addVertex(pose,x,y,0).setColor(-1).setUv(u,v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,-1);
    }
}
