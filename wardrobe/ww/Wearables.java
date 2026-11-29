package ww;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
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
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final Map<String,ModelPart> HATS=Map.of(
        "hood",hatModel("hood"),"mushroom",hatModel("mushroom"),"top_hat",hatModel("top_hat"));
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
        ModelPart hat=HATS.get(look.hat());
        if(hat!=null&&showHat){
            pose.pushPose();
            try{
                model.head.translateAndRotate(pose);
                var vertices=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
                int i=0;
                for(var shape:HatShape.forItem(look.hat())){
                    hat.getChild("part"+i++).render(pose,vertices,light,OverlayTexture.NO_OVERLAY,
                        0xff000000|shape.color());
                }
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

    private static ModelPart hatModel(String id){
        var mesh=new MeshDefinition();
        int i=0;
        for(var shape:HatShape.forItem(id)){
            var box=CubeListBuilder.create().texOffs(0,0).addBox(
                -shape.width()/2f,(float)shape.bottom()-shape.height()-8,-shape.depth()/2f,
                shape.width(),shape.height(),shape.depth());
            mesh.getRoot().addOrReplaceChild("part"+i++,box,PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,64,32).bakeRoot();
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
