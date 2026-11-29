package ww;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

final class MenuAvatar {
    private static PlayerModel<AbstractClientPlayer> wide,slim;

    static void draw(GuiGraphics gui,Client.Look look,int x,int y,int scale,float yaw,float pitch){
        var models=Minecraft.getInstance().getEntityModels();
        if(wide==null)wide=new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER),false);
        if(slim==null)slim=new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER_SLIM),true);
        var model=look.slim()?slim:wide;
        model.young=false;
        var pose=gui.pose();
        gui.flush();
        pose.pushPose();
        try{
            pose.translate(x,y+scale,120);
            pose.scale(scale*2,scale*2,-scale*2);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            var buffers=gui.bufferSource();
            model.renderToBuffer(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(look.skin())),
                LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            Wearables.renderOutfit(model,pose,buffers,LightTexture.FULL_BRIGHT,look,true,true,false,0,0);
            Brooch.renderPin(model,pose,buffers,LightTexture.FULL_BRIGHT,look,null,0);
            gui.flush();
        }finally{pose.popPose();}
    }
}
