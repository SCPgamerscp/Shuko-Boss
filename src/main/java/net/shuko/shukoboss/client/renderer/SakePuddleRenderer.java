package net.shuko.shukoboss.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.SakePuddleEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders the 4-block radius purple-to-amber sake puddle and its blue foxfire pillar eruption.
 */
public class SakePuddleRenderer extends EntityRenderer<SakePuddleEntity> {
    private static final ResourceLocation PUDDLE_TEX = ShukoBoss.id("textures/entity/sake_puddle.png");
    private static final ResourceLocation WHITE_TEX = ShukoBoss.id("textures/entity/white.png");

    public SakePuddleRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SakePuddleEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float radius = SakePuddleEntity.RADIUS;

        poseStack.pushPose();
        poseStack.translate(0.0, 0.04, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(age * 1.8F));

        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        Matrix3f norm = pose.normal();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(PUDDLE_TEX));
        int light = LightTexture.FULL_BRIGHT;

        int r = 255, g = 255, b = 255, a = 210;
        if (entity.isDetonated()) {
            r = 120;
            g = 225;
            b = 255;
            a = 235;
        } else if (age > SakePuddleEntity.FUSE_TICKS - 18) {
            float flash = 0.5F + 0.5F * Mth.sin(age * 1.4F);
            r = (int) Mth.lerp(flash, 255, 130);
            g = (int) Mth.lerp(flash, 220, 235);
            b = 255;
        }

        vtx(consumer, mat, norm, light, -radius, 0.0F, radius, 0.0F, 1.0F, r, g, b, a);
        vtx(consumer, mat, norm, light, radius, 0.0F, radius, 1.0F, 1.0F, r, g, b, a);
        vtx(consumer, mat, norm, light, radius, 0.0F, -radius, 1.0F, 0.0F, r, g, b, a);
        vtx(consumer, mat, norm, light, -radius, 0.0F, -radius, 0.0F, 0.0F, r, g, b, a);
        poseStack.popPose();

        // Blue foxfire pillar visual during simultaneous detonation
        if (entity.isDetonated()) {
            poseStack.pushPose();
            VertexConsumer beam = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            renderVerticalPillar(poseStack, beam, radius * 0.72F, 6.2F, 80, 195, 255, 135);
            renderVerticalPillar(poseStack, beam, radius * 0.38F, 6.8F, 210, 248, 255, 195);
            poseStack.popPose();
        }

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderVerticalPillar(PoseStack poseStack, VertexConsumer c, float rad, float height,
                                             int r, int g, int b, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        Matrix3f norm = pose.normal();
        int light = LightTexture.FULL_BRIGHT;
        int sides = 10;
        for (int i = 0; i < sides; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / sides);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / sides);
            float x0 = Mth.cos(a0) * rad, z0 = Mth.sin(a0) * rad;
            float x1 = Mth.cos(a1) * rad, z1 = Mth.sin(a1) * rad;
            // Outer
            vtx(c, mat, norm, light, x0, 0.0F, z0, 0.0F, 1.0F, r, g, b, alpha);
            vtx(c, mat, norm, light, x1, 0.0F, z1, 1.0F, 1.0F, r, g, b, alpha);
            vtx(c, mat, norm, light, x1, height, z1, 1.0F, 0.0F, r, g, b, 0);
            vtx(c, mat, norm, light, x0, height, z0, 0.0F, 0.0F, r, g, b, 0);
            // Inner
            vtx(c, mat, norm, light, x0, height, z0, 0.0F, 0.0F, r, g, b, 0);
            vtx(c, mat, norm, light, x1, height, z1, 1.0F, 0.0F, r, g, b, 0);
            vtx(c, mat, norm, light, x1, 0.0F, z1, 1.0F, 1.0F, r, g, b, alpha);
            vtx(c, mat, norm, light, x0, 0.0F, z0, 0.0F, 1.0F, r, g, b, alpha);
        }
    }

    private static void vtx(VertexConsumer c, Matrix4f mat, Matrix3f norm, int light,
                            float x, float y, float z, float u, float v, int r, int g, int b, int a) {
        c.vertex(mat, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(norm, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(SakePuddleEntity entity) {
        return PUDDLE_TEX;
    }
}
