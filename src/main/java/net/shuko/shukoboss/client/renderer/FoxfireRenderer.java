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
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.entity.FoxfireProjectile;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Camera-facing glowing billboard for foxfire (based on the vanilla dragon fireball renderer).
 */
public class FoxfireRenderer extends EntityRenderer<FoxfireProjectile> {
    private static final ResourceLocation TEXTURE = ShukoBoss.id("textures/entity/foxfire.png");
    private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(TEXTURE);

    public FoxfireRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected int getBlockLightLevel(FoxfireProjectile entity, BlockPos pos) {
        return 15;
    }

    @Override
    public void render(FoxfireProjectile entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        float pulse = 1.0F + 0.15F * (float) Math.sin((entity.tickCount + partialTick) * 0.6F);
        poseStack.scale(1.1F * pulse, 1.1F * pulse, 1.1F * pulse);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        VertexConsumer consumer = buffer.getBuffer(RENDER_TYPE);
        int light = LightTexture.FULL_BRIGHT;
        vertex(consumer, matrix, normal, light, 0.0F, 0, 0, 1);
        vertex(consumer, matrix, normal, light, 1.0F, 0, 1, 1);
        vertex(consumer, matrix, normal, light, 1.0F, 1, 1, 0);
        vertex(consumer, matrix, normal, light, 0.0F, 1, 0, 0);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal, int light, float x, int y, int u, int v) {
        consumer.vertex(matrix, x - 0.5F, (float) y - 0.25F, 0.0F)
                .color(255, 255, 255, 255)
                .uv((float) u, (float) v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(normal, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(FoxfireProjectile entity) {
        return TEXTURE;
    }
}
