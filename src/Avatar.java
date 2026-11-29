import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import ww.HatShape;
import ww.SkinGeometry;

final class Avatar extends JComponent {
    BufferedImage skin;boolean follow=true;double yaw=-.24,pitch=.07;String identity="";
    BufferedImage cape; String hat="", pin="", title=""; double zoom=1, turn=0; boolean studio;
    private double targetZoom=1,targetTurn;
    final javax.swing.Timer motion=new javax.swing.Timer(16,e->{
        if(studio){
            double nextTurn=approach(turn,targetTurn),nextZoom=approach(zoom,targetZoom);
            if(turn!=nextTurn||zoom!=nextZoom){turn=nextTurn;zoom=nextZoom;repaint();}
        }else track();
    });
    static double approach(double current,double target){
        return Math.abs(target-current)<.001?target:current+(target-current)*.24;
    }
    void setTurn(double angle){targetTurn=angle;}
    void setZoom(double factor){targetZoom=factor;}
    Avatar(){setPreferredSize(new Dimension(160,145));}
    public void addNotify(){super.addNotify();motion.start();}
    public void removeNotify(){motion.stop();super.removeNotify();}
    void track(){if(!isShowing())return;double y=-.24,p=.07;
        if(follow){var pointer=MouseInfo.getPointerInfo();if(pointer!=null){Point c=getLocationOnScreen(),m=pointer.getLocation();y=Math.clamp((m.x-c.x-getWidth()/2)/200.,-.68,.68);p=Math.clamp((c.y+getHeight()*.28-m.y)/220.,-.35,.35);}}
        if(Math.abs(y-yaw)+Math.abs(p-pitch)>.006){yaw+=(y-yaw)*.25;pitch+=(p-pitch)*.25;repaint();}}
    static Path custom(String name){return LauncherUpdates.home().resolve("skins/"+name+".png");}
    static BufferedImage read(Path f)throws Exception{
        if(!Files.isRegularFile(f)||Files.size(f)>1048576)return null;
        try(var input=ImageIO.createImageInputStream(f.toFile())){var readers=ImageIO.getImageReaders(input);if(!readers.hasNext())return null;var r=readers.next();try{r.setInput(input);return r.getFormatName().equalsIgnoreCase("png")&&r.getWidth(0)==64&&(r.getHeight(0)==64||r.getHeight(0)==32)?r.read(0):null;}finally{r.dispose();}}
    }
    private long appearanceRequest;
    void load(Path game,String name){
        identity=name;
        long request=++appearanceRequest;
        new Thread(()->{BufferedImage texture=null;String hatId="",capeId="",pinId="";
            try(var jar=new java.util.zip.ZipFile(Frontier.mc().resolve("versions/1.21.1/1.21.1.jar").toFile())){
                var entry=jar.getEntry("assets/minecraft/textures/entity/player/wide/steve.png");
                if(entry!=null)try(var in=jar.getInputStream(entry)){texture=ImageIO.read(in);}
            }catch(Exception ignored){}
            try{
                boolean test=AccountPanel.test();String token=AccountPanel.token(test);
                if(token!=null&&name.matches("[A-Za-z0-9_]{1,24}")){
                    var data=AccountPanel.api(test,"/wardrobe/player/"+name,null,token);
                    if(data!=null&&data.has("member")&&data.get("member").getAsBoolean()){
                        if(!data.get("skin").getAsString().isEmpty())
                            texture=ImageIO.read(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(data.get("skin").getAsString())));
                        hatId=data.has("hat")?data.get("hat").getAsString():"";
                        capeId=data.has("cape")?data.get("cape").getAsString():"";
                        pinId=data.get("accessory").getAsString();
                    }
                }
            }catch(Exception ignored){}
            var image=texture;String equippedHat=hatId,equippedPin=pinId;
            var equippedCape=capeId.matches("cape_[1-4]")?Look.art("wardrobe/"+capeId+".png"):null;
            SwingUtilities.invokeLater(()->{
                if(appearanceRequest!=request)return;
                skin=image;hat=equippedHat;cape=equippedCape;pin=equippedPin;repaint();
            });
        },"WoidWatch skin").start();
    }
    record V(double x,double y,double z){}
    V transform(double x,double y,double z,double a,double p){double u=x*Math.cos(a)+z*Math.sin(a),v=-x*Math.sin(a)+z*Math.cos(a);return new V(u,y*Math.cos(p)-v*Math.sin(p),y*Math.sin(p)+v*Math.cos(p));}
    private BufferedImage frame;
    private int[] pixels;
    private float[] depths;
    private double projectionScale, originX, originY;

    private void beginFrame(int width,int height){
        if(frame==null||frame.getWidth()!=width||frame.getHeight()!=height){
            frame=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
            pixels=((java.awt.image.DataBufferInt)frame.getRaster().getDataBuffer()).getData();
            depths=new float[width*height];
        }
        Arrays.fill(pixels,0);
        Arrays.fill(depths,Float.NEGATIVE_INFINITY);
    }

    private void quad(V tl,V tr,V bl,BufferedImage texture,int u,int v,int tw,int th,int base,double light){
        double ox=originX+tl.x*projectionScale,oy=originY+tl.y*projectionScale;
        double ax=(tr.x-tl.x)*projectionScale,ay=(tr.y-tl.y)*projectionScale;
        double bx=(bl.x-tl.x)*projectionScale,by=(bl.y-tl.y)*projectionScale;
        double determinant=ax*by-ay*bx;
        if(determinant<=.001)return;
        int minX=Math.max(0,(int)Math.floor(ox+Math.min(0,ax)+Math.min(0,bx)));
        int minY=Math.max(0,(int)Math.floor(oy+Math.min(0,ay)+Math.min(0,by)));
        int width=frame.getWidth(),height=frame.getHeight();
        int maxX=Math.min(width,(int)Math.ceil(ox+Math.max(0,ax)+Math.max(0,bx)));
        int maxY=Math.min(height,(int)Math.ceil(oy+Math.max(0,ay)+Math.max(0,by)));
        double az=tr.z-tl.z,bz=bl.z-tl.z;
        boolean textured=texture!=null&&u+tw<=texture.getWidth()&&v+th<=texture.getHeight();
        for(int y=minY;y<maxY;y++){
            for(int x=minX;x<maxX;x++){
                double dx=x+.5-ox,dy=y+.5-oy;
                double a=(dx*by-dy*bx)/determinant,b=(ax*dy-ay*dx)/determinant;
                if(a<0||a>=1||b<0||b>=1)continue;
                int index=y*width+x;
                float depth=(float)(tl.z+a*az+b*bz);
                if(depth<depths[index])continue;
                int color=textured?texture.getRGB(u+(int)(a*tw),v+(int)(b*th)):base;
                if((color>>>24)<128){if(base==0)continue;color=base;}
                pixels[index]=0xff000000|((int)((color>>16&255)*light)<<16)
                    |((int)((color>>8&255)*light)<<8)|(int)((color&255)*light);
                depths[index]=depth;
            }
        }
    }
    private static V offset(V point,V center,double y){
        return new V(point.x+center.x,point.y+center.y+y,point.z+center.z);
    }
    double bodyAngle;
    void block(double cx,double cy,int w,int h,int d,int u,int v,double a,double p,Color color,double expand){
        box(transform(cx,0,0,bodyAngle,0),cy,w,h,d,u,v,a,p,color,expand,skin);
    }
    private void box(V center,double cy,int w,int h,int d,int u,int v,double a,double p,Color color,double expand,BufferedImage texture){
        double x=w/2.+expand,y=h/2.+expand,z=d/2.+expand;V[] pts=new V[8];
        for(int i=0;i<8;i++)pts[i]=transform((i%2==0?-x:x),((i&2)==0?-y:y),((i&4)==0?-z:z),a,p);
        int[][] faces={{4,5,6,u+d,v+d,w,h},{0,4,2,u,v+d,d,h},{5,1,7,u+d+w,v+d,d,h},{0,1,4,u+d,v,w,d},{1,0,3,u+2*d+w,v+d,w,h},{6,7,2,u+d+w,v,w,d}};
        for(int j=0;j<faces.length;j++){
            int[] f=faces[j];
            quad(offset(pts[f[0]],center,cy),offset(pts[f[1]],center,cy),offset(pts[f[2]],center,cy),
                texture,f[3],f[4],f[5],f[6],expand==0?color.getRGB():0,j==0?1:.84);
        }
    }
    private void accessory(BufferedImage image,double x,double y,double z,double w,double h,double angle,int color){
        var a=transform(x-w/2,y,z,angle,0);
        var b=transform(x+w/2,y,z,angle,0);
        var c=transform(x-w/2,y+h,z,angle,0);
        var d=transform(x+w/2,y+h,z,angle,0);
        int tw=image==null?1:image.getWidth(),th=image==null?1:image.getHeight();
        quad(a,b,c,image,0,0,tw,th,color,1);
        if(image!=null)quad(b,a,d,image,0,0,tw,th,0,.9);
    }
    private void drawHat(double angle){
        for(var shape:HatShape.forItem(hat)){
            double centerY=shape.bottom()-shape.height()/2.;
            V center=transform(0,centerY-4,0,angle,pitch);
            box(center,4,shape.width(),shape.height(),shape.depth(),0,0,angle,pitch,
                new Color(shape.color()),0,null);
        }
    }
    protected void paintComponent(Graphics gr){var g=(Graphics2D)gr.create();int w=getWidth(),h=getHeight();
        g.setPaint(new RadialGradientPaint(w*.5f,h*.55f,Math.max(1,h*.6f),new float[]{0,1},new Color[]{new Color(44,81,78),Look.INK}));g.fillRect(0,0,w,h);
        g.setColor(new Color(97,166,151,40));g.drawOval(w/2-49,h-21,98,13);g.drawOval(w/2-37,h-18,74,8);
        double s=Math.min(studio?(h-30)/51.:(h-19)/42.,w/25.)*zoom;
        if(s<=0){g.dispose();return;}
        beginFrame(w,h);
        projectionScale=s;
        originX=w/2.;
        originY=(h-16)/2.-12*s;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int arm=skin!=null&&SkinGeometry.isSlim(skin.getWidth(),skin.getHeight(),skin::getRGB)?3:4;boolean modern=skin!=null&&skin.getHeight()==64;
        double body=studio?turn:-.10;
        double headAngle=studio?body:body+yaw;
        bodyAngle=body;
        if(cape!=null)accessory(cape,0,8,-2.7,10,17,body,0);
        block(-2,26,4,12,4,0,16,body,0,Look.PANEL,0);block(2,26,4,12,4,modern?16:0,modern?48:16,body,0,Look.PANEL,0);
        block(0,14,8,12,4,16,16,body,0,Look.MINT,0);
        block(-4-arm/2.,14,arm,12,4,40,16,body,0,Look.MUTED,0);block(4+arm/2.,14,arm,12,4,modern?32:40,modern?48:16,body,0,Look.MUTED,0);
        if(modern){block(0,14,8,12,4,16,32,body,0,Look.MINT,.18);block(-4-arm/2.,14,arm,12,4,40,32,body,0,Look.MUTED,.18);block(4+arm/2.,14,arm,12,4,48,48,body,0,Look.MUTED,.18);block(-2,26,4,12,4,0,32,body,0,Look.PANEL,.15);block(2,26,4,12,4,0,48,body,0,Look.PANEL,.15);}
        block(0,4,8,8,8,0,0,headAngle,pitch,Look.GOLD,0);
        if(skin!=null)block(0,4,8,8,8,32,0,headAngle,pitch,Look.GOLD,.38);
        drawHat(headAngle);
        if(!pin.isEmpty())
            accessory(null,2,10,2.3,1.2,1.2,body,pin.equals("amethyst")?0xffc48efa:0xffe79460);
        g.drawImage(frame,0,0,null);
        g.translate(originX,originY);
        g.scale(s,s);
        if(studio&&!title.isEmpty()){
            g.setFont(Look.font(1,true));g.setColor(Look.GOLD);
            g.drawString(title,(float)(-g.getFontMetrics().stringWidth(title)/2.),-6);
        }
        g.dispose();}
}
