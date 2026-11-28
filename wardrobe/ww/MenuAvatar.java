package ww;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

final class MenuAvatar {
    static void draw(GuiGraphics gui,Client.Look look,int x,int y,int scale){
        var pose=gui.pose();pose.pushPose();
        try{
            pose.translate(x,y,0);pose.scale(scale,scale,1);
            var skin=look.skin();
            if(!look.cape().isEmpty())wearable(gui,look.cape(),-6,8,12,20);
            part(gui,skin,-4,0,8,8,8,8);part(gui,skin,-4,0,8,8,40,8);
            part(gui,skin,-4,8,8,12,20,20);part(gui,skin,-4,8,8,12,20,36);
            part(gui,skin,-8,8,4,12,44,20);part(gui,skin,-8,8,4,12,44,36);
            part(gui,skin,4,8,4,12,36,52);part(gui,skin,4,8,4,12,52,52);
            part(gui,skin,-4,20,4,12,4,20);part(gui,skin,-4,20,4,12,4,36);
            part(gui,skin,0,20,4,12,20,52);part(gui,skin,0,20,4,12,4,52);
            if(!look.hat().isEmpty())wearable(gui,look.hat(),-5,-5,10,8);
            if(!look.accessory().isEmpty())gui.fill(2,11,3,12,look.accessory().equals("amethyst")?0xffc88dfa:0xffe79460);
        }finally{pose.popPose();}
    }
    private static void part(GuiGraphics gui,ResourceLocation skin,int x,int y,int w,int h,int u,int v){
        gui.blit(skin,x,y,(float)u,(float)v,w,h,64,64);
    }
    private static void wearable(GuiGraphics gui,String id,int x,int y,int w,int h){
        var texture=ResourceLocation.fromNamespaceAndPath("woidwatch_wardrobe","textures/wearables/"+id+".png");
        gui.blit(texture,x,y,w,h,0f,0f,1,1,1,1);
    }
}
