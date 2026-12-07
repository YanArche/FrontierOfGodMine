package net.kdt.pojavlaunch;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.ArrayList;
import java.util.Comparator;

/** Lightweight textured 3D fitting room; only redraws when the angle or item changes. */
final class WoidWatchAvatarView extends View {
    private static final class Face {
        final Bitmap image; final float[] uv, points; final float depth;
        Face(Bitmap image,float[] uv,float[] points,float depth) {
            this.image=image;this.uv=uv;this.points=points;this.depth=depth;
        }
    }
    private final ArrayList<Face> faces=new ArrayList<>(40);
    private final Paint pixels=new Paint();
    private static final int TEXEL_SCALE=4;
    private final Paint background=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accent=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF stageBounds=new RectF();
    private final Matrix transform=new Matrix();
    private final Path clip=new Path();
    private final Bitmap skin;
    private Bitmap cape;
    private final boolean slim;
    private float yaw=-24,lastX,downX,downY,centerX,centerY,scale;
    private final int touchSlop;
    private boolean rotating;
    WoidWatchAvatarView(Context context,Bitmap skin) {
        super(context);
        slim=isSlim(skin);
        touchSlop=ViewConfiguration.get(context).getScaledTouchSlop();
        // Keep the 64x64 atlas pixel art crisp on hardware canvases that
        // interpolate transformed bitmaps regardless of the native filter flag.
        this.skin=Bitmap.createScaledBitmap(skin,64*TEXEL_SCALE,64*TEXEL_SCALE,false);
        pixels.setFilterBitmap(false);
        pixels.setAntiAlias(false);
        setContentDescription("Трёхмерная примерка скина. Проведи пальцем, чтобы повернуть.");
    }
    private static boolean isSlim(Bitmap skin) {
        for(int y=0;y<12;y++) if(Color.alpha(skin.getPixel(54,20+y))!=0||
           Color.alpha(skin.getPixel(55,20+y))!=0||Color.alpha(skin.getPixel(46,52+y))!=0||
           Color.alpha(skin.getPixel(47,52+y))!=0) return false;
        return true;
    }
    boolean hasSlimArms(){return slim;}
    void showCape(Bitmap value, boolean lookBack) {
        cape=value;if(lookBack)yaw=180;invalidate();
    }
    void turn(boolean back) {yaw=back?180:0;invalidate();}
    @Override public boolean onTouchEvent(MotionEvent event) {
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                rotating=false;downX=lastX=event.getX();downY=event.getY();return true;
            case MotionEvent.ACTION_MOVE:
                float x=event.getX();
                float dx=Math.abs(x-downX),dy=Math.abs(event.getY()-downY);
                if(!rotating&&dx>=touchSlop&&dx>dy){
                    rotating=true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if(rotating){
                    yaw=(yaw+(x-lastX)*.55f)%360;
                    lastX=x;postInvalidateOnAnimation();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if(rotating)getParent().requestDisallowInterceptTouchEvent(false);
                rotating=false;return true;
            default:return true;
        }
    }
    @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
        super.onSizeChanged(width,height,oldWidth,oldHeight);
        float edge=getResources().getDisplayMetrics().density;
        stageBounds.set(edge*.5f,edge*.5f,width-edge*.5f,height-edge*.5f);
        if(width>0&&height>0)background.setShader(new RadialGradient(width*.5f,height*.69f,
            Math.max(width,height)*.58f,new int[]{0xff5a3f77,0xff211732,0xff15101e},
            new float[]{0f,.65f,1f},Shader.TileMode.CLAMP));
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        centerX=getWidth()*.5f;centerY=getHeight()*.49f;
        scale=Math.min(getWidth()/24f,getHeight()/41f);
        float dp=getResources().getDisplayMetrics().density;
        float corner=20*dp;
        canvas.drawRoundRect(stageBounds,corner,corner,background);
        accent.setStyle(Paint.Style.STROKE);accent.setColor(0xff493961);accent.setStrokeWidth(dp);
        canvas.drawRoundRect(stageBounds,corner,corner,accent);
        accent.setStyle(Paint.Style.FILL);accent.setColor(0x44110b16);
        float ground=centerY+16.9f*scale;
        canvas.drawOval(centerX-8.5f*scale,ground-1.6f*scale,centerX+8.5f*scale,ground+1.6f*scale,accent);
        faces.clear();
        int arm=slim?3:4;
        body(-4,-16,8,8,8,0,0,32,0);body(-4,-8,8,12,4,16,16,16,32);
        body(-4-arm,-8,arm,12,4,40,16,40,32);body(4,-8,arm,12,4,32,48,48,48);
        body(-4,4,4,12,4,0,16,0,32);body(0,4,4,12,4,16,48,0,48);
        if(cape!=null){
            float z=-2.7f,w=5,down=8,up=-8;
            face(cape,0,0,cape.getWidth(),cape.getHeight(),-w,up,z,w,up,z,w,down,z-.6f,-w,down,z-.6f);
            face(cape,0,0,cape.getWidth(),cape.getHeight(),w,up,z,-w,up,z,-w,down,z-.6f,w,down,z-.6f);
        }
        faces.sort(Comparator.comparingDouble(a->a.depth));
        for(Face f:faces){
            transform.reset();
            if(!transform.setPolyToPoly(f.uv,0,f.points,0,4))continue;
            clip.reset();clip.moveTo(f.points[0],f.points[1]);
            for(int i=2;i<8;i+=2)clip.lineTo(f.points[i],f.points[i+1]);
            clip.close();
            int save=canvas.save();canvas.clipPath(clip);canvas.drawBitmap(f.image,transform,pixels);canvas.restoreToCount(save);
        }
    }
    private void body(float x,float y,int w,int h,int d,int u,int v,int u2,int v2){
        cube(x,y,w,h,d,u,v,0);cube(x,y,w,h,d,u2,v2,.16f);
    }
    private void cube(float x,float y,int w,int h,int d,int u,int v,float layer){
        float l=x-layer,r=x+w+layer,t=y-layer,b=y+h+layer,n=d*.5f+layer,f=-n;
        face(skin,u+d,v+d,w,h,l,t,n,r,t,n,r,b,n,l,b,n);
        face(skin,u+2*d+w,v+d,w,h,r,t,f,l,t,f,l,b,f,r,b,f);
        face(skin,u+d+w,v+d,d,h,r,t,n,r,t,f,r,b,f,r,b,n);
        face(skin,u,v+d,d,h,l,t,f,l,t,n,l,b,n,l,b,f);
        face(skin,u+d,v,w,d,l,t,f,r,t,f,r,t,n,l,t,n);
        face(skin,u+d+w,v,w,d,l,b,n,r,b,n,r,b,f,l,b,f);
    }
    private void face(Bitmap image,int u,int v,int w,int h,float... xyz){
        float[] dst=new float[8];float sum=0;
        double a=Math.toRadians(yaw),c=Math.cos(a),s=Math.sin(a);
        for(int i=0;i<4;i++){
            int p=i*3;
            float x=xyz[p], y=xyz[p+1], z=xyz[p+2];
            float rx=(float)(x*c+z*s),rz=(float)(z*c-x*s);
            dst[2*i]=centerX+rx*scale;dst[2*i+1]=centerY+(y*.989f+rz*.148f)*scale;
            sum+=rz*.989f-y*.148f;
        }
        float cross=(dst[2]-dst[0])*(dst[5]-dst[1])-(dst[3]-dst[1])*(dst[4]-dst[0]);
        if(cross>0.02){
            int texels=image==skin?TEXEL_SCALE:1;
            float left=u*texels,top=v*texels,right=(u+w)*texels,bottom=(v+h)*texels;
            faces.add(new Face(image,new float[]{left,top,right,top,right,bottom,left,bottom},dst,sum*.25f));
        }
    }
}