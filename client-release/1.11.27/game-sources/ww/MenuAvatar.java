/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.mojang.blaze3d.vertex.PoseStack
 *  com.mojang.math.Axis
 *  net.minecraft.client.Minecraft
 *  net.minecraft.client.gui.GuiGraphics
 *  net.minecraft.client.model.PlayerModel
 *  net.minecraft.client.model.geom.EntityModelSet
 *  net.minecraft.client.model.geom.ModelLayers
 *  net.minecraft.client.player.AbstractClientPlayer
 *  net.minecraft.client.renderer.MultiBufferSource
 *  net.minecraft.client.renderer.MultiBufferSource$BufferSource
 *  net.minecraft.client.renderer.RenderType
 *  net.minecraft.client.renderer.texture.OverlayTexture
 *  net.minecraft.resources.ResourceLocation
 */
package ww;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import ww.Brooch;
import ww.Client;
import ww.Wearables;

final class MenuAvatar {
    private static PlayerModel<AbstractClientPlayer> wide;
    private static PlayerModel<AbstractClientPlayer> slim;

    MenuAvatar() {
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    static void draw(GuiGraphics guiGraphics, Client.Look look, int n, int n2, int n3, float f, float f2) {
        EntityModelSet entityModelSet = Minecraft.getInstance().getEntityModels();
        if (wide == null) {
            wide = new PlayerModel(entityModelSet.bakeLayer(ModelLayers.PLAYER), false);
        }
        if (slim == null) {
            slim = new PlayerModel(entityModelSet.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        PlayerModel<AbstractClientPlayer> playerModel = look.slim() ? slim : wide;
        playerModel.young = false;
        PoseStack poseStack = guiGraphics.pose();
        guiGraphics.flush();
        poseStack.pushPose();
        try {
            poseStack.translate((float)n, (float)(n2 + n3), 120.0f);
            poseStack.scale((float)(n3 * 2), (float)(n3 * 2), (float)(-n3 * 2));
            poseStack.mulPose(Axis.XP.rotationDegrees(f2));
            poseStack.mulPose(Axis.YP.rotationDegrees(f));
            MultiBufferSource.BufferSource bufferSource = guiGraphics.bufferSource();
            playerModel.renderToBuffer(poseStack, bufferSource.getBuffer(RenderType.entityCutoutNoCull((ResourceLocation)look.skin())), 0xF000F0, OverlayTexture.NO_OVERLAY);
            Wearables.renderOutfit(playerModel, poseStack, (MultiBufferSource)bufferSource, 0xF000F0, look, true, true, false, 0.0f, 0.0f);
            if ("bone_wings".equals(look.cape()) && BoneWingModel.ready()) {
                BoneWingModel.beginPreview();
                try { BoneWingModel.render(playerModel, poseStack, bufferSource, 0xF000F0, 0.0f, false); }
                finally { BoneWingModel.endPreview(); }
            } else if ("copper_elytra".equals(look.cape())) {
                CopperExactPreview.draw(playerModel, poseStack, bufferSource, 0xF000F0);
            }
            Brooch.renderPin(playerModel, poseStack, (MultiBufferSource)bufferSource, 0xF000F0, look, null, 0);
            guiGraphics.flush();
        }
        finally {
            poseStack.popPose();
        }
    }
}

