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
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.HyakkiArrayEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Renders the rotating 15-block foxfire barrage rings and ground ritual boundary for 神社の大宴会・百鬼狐火陣.
 */
public class HyakkiArrayRenderer extends EntityRenderer<HyakkiArrayEntity> {
    private static final ResourceLocation FOXFIRE_TEX = ShukoBoss.id("textures/entity/foxfire.png");
    private static final ResourceLocation WHITE_TEX = ShukoBoss.id("textures/entity/white.png");

    public HyakkiArrayRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected int getBlockLightLevel(HyakkiArrayEntity entity, BlockPos pos) {
        return 15;
    }

    @Override
    public void render(HyakkiArrayEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float fade = age > HyakkiArrayEntity.DURATION_TICKS - 10
                ? Mth.clamp((HyakkiArrayEntity.DURATION_TICKS - age) / 10.0F, 0.0F, 1.0F)
                : 1.0F;
        int alpha = (int) (250 * fade);

        // 1) Rotating 15-block and 8.5-block foxfire barrage ring orbs
        List<Vec3> orbs = HyakkiArrayEntity.computeOrbOffsets(age);
        VertexConsumer orbBuffer = buffer.getBuffer(RenderType.entityTranslucent(FOXFIRE_TEX));
        for (int i = 0; i < orbs.size(); i++) {
            Vec3 off = orbs.get(i);
            poseStack.pushPose();
            poseStack.translate(off.x, off.y, off.z);
            float scale = (i < HyakkiArrayEntity.OUTER_ORBS ? 1.55F : 1.35F)
                    * (1.0F + 0.14F * Mth.sin(age * 0.5F + i));
            poseStack.scale(scale, scale, scale);
            poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            drawBillboard(poseStack, orbBuffer, alpha);
            poseStack.popPose();
        }

        // 2) Glowing 15-block shrine boundary circle on the ground
        float expand = Mth.clamp(age / 18.0F, 0.12F, 1.0F);
        float ringR = (float) (HyakkiArrayEntity.OUTER_RADIUS * expand);
        VertexConsumer ringBuffer = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        drawGroundRing(poseStack, ringBuffer, ringR, 0.18F, 95, 200, 255, (int) (140 * fade));

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawBillboard(PoseStack poseStack, VertexConsumer c, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int l = LightTexture.FULL_BRIGHT;
        vtx(c, m, n, l, -0.5F, -0.5F, 0.0F, 0.0F, 1.0F, 255, 255, 255, alpha);
        vtx(c, m, n, l, 0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 255, 255, 255, alpha);
        vtx(c, m, n, l, 0.5F, 0.5F, 0.0F, 1.0F, 0.0F, 255, 255, 255, alpha);
        vtx(c, m, n, l, -0.5F, 0.5F, 0.0F, 0.0F, 0.0F, 255, 255, 255, alpha);
    }

    private static void drawGroundRing(PoseStack poseStack, VertexConsumer c, float radius, float halfThickness,
                                       int r, int g, int b, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int l = LightTexture.FULL_BRIGHT;
        int segments = 48;
        float rIn = Math.max(0.1F, radius - halfThickness);
        float rOut = radius + halfThickness;
        float y = 0.06F;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / segments);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / segments);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vtx(c, m, n, l, c0 * rIn, y, s0 * rIn, 0.0F, 0.0F, r, g, b, alpha);
            vtx(c, m, n, l, c0 * rOut, y, s0 * rOut, 0.0F, 1.0F, r, g, b, alpha);
            vtx(c, m, n, l, c1 * rOut, y, s1 * rOut, 1.0F, 1.0F, r, g, b, alpha);
            vtx(c, m, n, l, c1 * rIn, y, s1 * rIn, 1.0F, 0.0F, r, g, b, alpha);
        }
    }

    private static void vtx(VertexConsumer c, Matrix4f m, Matrix3f n, int light,
                            float x, float y, float z, float u, float v, int r, int g, int b, int a) {
        c.vertex(m, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(n, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(HyakkiArrayEntity entity) {
        return FOXFIRE_TEX;
    }
}
