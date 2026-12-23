import java.awt.image.*;import javax.imageio.ImageIO;import java.io.*;
public class CopperIcon40{
 public static void main(String[] args)throws Exception{
 Avatar a=new Avatar();a.studio=true;a.follow=false;a.skin=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
 for(int y=0;y<64;y++)for(int x=0;x<64;x++)a.skin.setRGB(x,y,0xff463d36);
 var blank=Launcher39Qa.render(a,"cape","",2.95);var wings=Launcher39Qa.render(a,"cape","copper_elytra",2.95);
 int x0=999,y0=999,x1=0,y1=0,n=0;BufferedImage raw=new BufferedImage(400,450,BufferedImage.TYPE_INT_ARGB);
 for(int y=0;y<450;y++)for(int x=0;x<400;x++)if(blank.getRGB(x,y)!=wings.getRGB(x,y)){raw.setRGB(x,y,wings.getRGB(x,y));x0=Math.min(x,x0);x1=Math.max(x,x1);y0=Math.min(y,y0);y1=Math.max(y,y1);n++;}
 if(n<100)throw new AssertionError("wings not visible");var crop=raw.getSubimage(x0,y0,x1-x0+1,y1-y0+1);ImageIO.write(crop,"png",new File("icon40/copper_elytra.png"));System.out.println(n+" pixels "+crop.getWidth()+"x"+crop.getHeight());
 }
}
