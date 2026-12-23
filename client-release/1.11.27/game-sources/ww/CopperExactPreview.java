package ww;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import java.lang.reflect.Method;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Preview-only bridge to the exact, published V91 native model. No real-player entitlement gate is modified. */
final class CopperExactPreview {
  private static final ResourceLocation TEX=ResourceLocation.fromNamespaceAndPath("woidwatch_wardrobe","textures/wearables/copper_elytra_v91.png");
  private record PreviewMesh(Matrix4f transform,Matrix3f normal,float[][] positions,float[][] normals,float[][] uv,float[][] indices){}
  private static boolean attempted;
  private static PreviewMesh[] cached;
  private static Method method(Class<?> cls,String name,Class<?>...args) throws ReflectiveOperationException {
    Method m=cls.getDeclaredMethod(name,args); m.setAccessible(true);return m;
  }
  static PreviewMesh[] load() {
    if(attempted) return cached; attempted=true;
    try {
      // Reuse the production loader and exact GLTF geometry, avoiding separately copied or re-modeled wings.
      Object[] meshes=(Object[])method(CopperV91Layer.class,"load").invoke(null);
      if(meshes.length!=2) throw new IllegalStateException("Expected two V91 wing meshes");
      ModelPart elytra=Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.ELYTRA);
      Method pose=method(CopperV91Layer.class,"pose",ModelPart.class);
      PreviewMesh[] result=new PreviewMesh[2];
      for(int i=0;i<2;i++) {
        Object mesh=meshes[i]; Class<?> c=mesh.getClass();
        Matrix4f transform=((Matrix4f)pose.invoke(null,elytra.getChild(i==0?"left_wing":"right_wing"))).mul((Matrix4f)method(c,"idle").invoke(mesh));
        result[i]=new PreviewMesh(transform,transform.normal(new Matrix3f()),(float[][])method(c,"positions").invoke(mesh),(float[][])method(c,"normals").invoke(mesh),(float[][])method(c,"uv").invoke(mesh),(float[][])method(c,"indices").invoke(mesh));
      }
      cached=result;
    } catch (ReflectiveOperationException|RuntimeException e) {LogUtils.getLogger().error("Unable to render exact copper wings in wardrobe preview",e);}
    return cached;
  }
  static void draw(PlayerModel<AbstractClientPlayer> model,PoseStack ps, MultiBufferSource buffers,int light) {
    PreviewMesh[] meshes=load(); if(meshes==null || !Minecraft.getInstance().getResourceManager().getResource(TEX).isPresent()) return;
    ps.pushPose();
    try {
      model.body.translateAndRotate(ps); // vanilla ElytraLayer offset is required by CopperV91Layer.pose
      ps.translate(0.0F, 0.0F, 0.125F);
      var vc=buffers.getBuffer(RenderType.armorCutoutNoCull(TEX)); var pose=ps.last(); var position=new Vector3f(); var normal=new Vector3f();
      for(PreviewMesh m:meshes) for(int j=0;j<m.indices.length;j+=3) for(int k=0;k<4;k++) {
        int idx=(int)m.indices[j+Math.min(k,2)][0];float[] p=m.positions[idx],n=m.normals[idx],u=m.uv[idx];
        m.transform.transformPosition(position.set(p[0],p[1],p[2])); m.normal.transform(normal.set(n[0],n[1],n[2]).normalize());
        vc.addVertex(pose,position.x,position.y,position.z).setColor(255,255,255,255).setUv(u[0],u[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,normal.x,normal.y,normal.z);
      }
    }finally{ps.popPose();}
  }
}

