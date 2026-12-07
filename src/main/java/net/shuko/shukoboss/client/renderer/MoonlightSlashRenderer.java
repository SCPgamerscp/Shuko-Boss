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
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.MoonlightSlashProjectile;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders the ground-hugging crescent slash wave for 妖酒・月華斬り.
 */
public class MoonlightSlashRenderer extends EntityRenderer<MoonlightSlashProjectile> {
    private static final ResourceLocation TEXTURE = ShukoBoss.id("textures/entity/moonlight_slash.png");
    private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(TEXTURE);

    public MoonlightSlashRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected int getBlockLightLevel(MoonlightSlashProjectile entity, BlockPos pos) {
        return 15;
    }

    @Override
    public void render(MoonlightSlashProjectile entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.translate(0.0, 0.35, 0.0);
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getTilt()));

        float fade = 1.0F - Mth.clamp((entity.tickCount + partialTick - (MoonlightSlashProjectile.MAX_LIFE - 6)) / 6.0F, 0.0F, 0.85F);
        int alpha = (int) (245 * fade);

        VertexConsumer consumer = buffer.getBuffer(RENDER_TYPE);
        drawCrescentQuad(poseStack, consumer, 1.55F, 1.35F, alpha);

        // Second angled crescent layer for 3D volume from all viewing angles
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(22.0F));
        drawCrescentQuad(poseStack, consumer, 1.45F, 1.25F, (int) (175 * fade));
        poseStack.popPose();

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawCrescentQuad(PoseStack poseStack, VertexConsumer consumer, float halfW, float halfL, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        Matrix3f norm = pose.normal();
        int light = LightTexture.FULL_BRIGHT;

        // Top face (leading edge of crescent texture is v = 0 -> +Z forward in rotated space)
        vtx(consumer, mat, norm, light, -halfW, 0.0F, halfL, 0.0F, 0.0F, alpha);
        vtx(consumer, mat, norm, light, -halfW, 0.0F, -halfL, 0.0F, 1.0F, alpha);
        vtx(consumer, mat, norm, light, halfW, 0.0F, -halfL, 1.0F, 1.0F, alpha);
        vtx(consumer, mat, norm, light, halfW, 0.0F, halfL, 1.0F, 0.0F, alpha);

        // Bottom face (backface visibility)
        vtx(consumer, mat, norm, light, halfW, 0.0F, halfL, 1.0F, 0.0F, alpha);
        vtx(consumer, mat, norm, light, halfW, 0.0F, -halfL, 1.0F, 1.0F, alpha);
        vtx(consumer, mat, norm, light, -halfW, 0.0F, -halfL, 0.0F, 1.0F, alpha);
        vtx(consumer, mat, norm, light, -halfW, 0.0F, halfL, 0.0F, 0.0F, alpha);
    }

    private static void vtx(VertexConsumer c, Matrix4f mat, Matrix3f norm, int light,
                            float x, float y, float z, float u, float v, int alpha) {
        c.vertex(mat, x, y, z)
                .color(255, 255, 255, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(norm, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(MoonlightSlashProjectile entity) {
        return TEXTURE;
    }
}
