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
import net.shuko.shukoboss.entity.ToriiLaserEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders the floating 3D vermilion shrine Torii gate (赤い鳥居), its 2-second sight-line telegraph,
 * and the piercing blue-white foxfire laser beam (鳥居の結界・狐火レーザー).
 */
public class ToriiLaserRenderer extends EntityRenderer<ToriiLaserEntity> {
    private static final ResourceLocation WHITE_TEX = ShukoBoss.id("textures/entity/white.png");

    public ToriiLaserRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected int getBlockLightLevel(ToriiLaserEntity entity, BlockPos pos) {
        return 15;
    }

    @Override
    public void render(ToriiLaserEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float aimYaw = entity.getAimYaw();
        float aimPitch = entity.getAimPitch();
        float beamLen = entity.getBeamLength();
        int state = entity.getLaserState();

        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // 1) Floating 3D Vermilion Torii Gate facing the aimed yaw
        poseStack.pushPose();
        float appearScale = Mth.clamp(age / 8.0F, 0.1F, 1.0F);
        if (state == ToriiLaserEntity.STATE_FADING) {
            appearScale *= Mth.clamp((ToriiLaserEntity.TOTAL_LIFE - age) / 6.0F, 0.0F, 1.0F);
        }
        poseStack.scale(appearScale, appearScale, appearScale);
        poseStack.mulPose(Axis.YP.rotationDegrees(-aimYaw));
        renderToriiGate(poseStack, consumer, 230);
        poseStack.popPose();

        // 2) Sight-line telegraph (0..2s) or Piercing Foxfire Laser Beam
        poseStack.pushPose();
        poseStack.translate(0.0, ToriiLaserEntity.BEAM_ORIGIN_Y_OFFSET, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-aimYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(aimPitch));

        if (state == ToriiLaserEntity.STATE_TELEGRAPH) {
            float progress = Mth.clamp(age / ToriiLaserEntity.TELEGRAPH_TICKS, 0.0F, 1.0F);
            boolean locked = age >= ToriiLaserEntity.TELEGRAPH_TICKS - 8;
            float pulse = locked ? (0.55F + 0.45F * Mth.sin(age * 1.9F)) : (0.45F + 0.35F * progress);
            float thickness = locked ? 0.055F : 0.035F;
            int r = locked ? 120 : 255;
            int g = locked ? 235 : 55;
            int b = locked ? 255 : 85;
            renderBox(poseStack, consumer, -thickness, -thickness, 0.0F, thickness, thickness, beamLen,
                    r, g, b, (int) (215 * pulse));
        } else if (state == ToriiLaserEntity.STATE_FIRING) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(age * 14.0F));
            float pulse = 1.0F + 0.12F * Mth.sin(age * 1.6F);
            float core = 0.20F * pulse;
            float mid = 0.42F * pulse;
            float outer = 0.65F * pulse;
            // Brilliant white core -> cyan foxfire -> spiritual violet-red outer aura
            renderBox(poseStack, consumer, -core, -core, 0.0F, core, core, beamLen, 245, 255, 255, 245);
            renderBox(poseStack, consumer, -mid, -mid, 0.0F, mid, mid, beamLen, 75, 205, 255, 165);
            renderBox(poseStack, consumer, -outer, -outer, 0.0F, outer, outer, beamLen, 160, 70, 255, 85);
        }
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderToriiGate(PoseStack poseStack, VertexConsumer c, int alpha) {
        // Obsidian pillar bases (亀腹)
        renderBox(poseStack, c, -1.02F, 0.0F, -0.14F, -0.74F, 0.26F, 0.14F, 32, 22, 28, alpha);
        renderBox(poseStack, c, 0.74F, 0.0F, -0.14F, 1.02F, 0.26F, 0.14F, 32, 22, 28, alpha);
        // Vermilion pillars (柱)
        renderBox(poseStack, c, -0.98F, 0.26F, -0.11F, -0.78F, 2.45F, 0.11F, 218, 30, 38, alpha);
        renderBox(poseStack, c, 0.78F, 0.26F, -0.11F, 0.98F, 2.45F, 0.11F, 218, 30, 38, alpha);
        // Tie beam (貫)
        renderBox(poseStack, c, -1.28F, 1.88F, -0.09F, 1.28F, 2.04F, 0.09F, 218, 30, 38, alpha);
        // Center tablet (額束 - gold rim)
        renderBox(poseStack, c, -0.14F, 2.04F, -0.10F, 0.14F, 2.38F, 0.10F, 255, 205, 65, alpha);
        // Upper lintel (島木 + 笠木)
        renderBox(poseStack, c, -1.38F, 2.38F, -0.13F, 1.38F, 2.54F, 0.13F, 225, 36, 42, alpha);
        renderBox(poseStack, c, -1.52F, 2.54F, -0.16F, 1.52F, 2.68F, 0.16F, 32, 22, 28, alpha);
        // Glowing foxfire core orb inside the archway
        renderBox(poseStack, c, -0.14F, 1.21F, -0.14F, 0.14F, 1.49F, 0.14F, 130, 230, 255, 220);
    }

    private static void renderBox(PoseStack poseStack, VertexConsumer c,
                                  float x0, float y0, float z0, float x1, float y1, float z1,
                                  int r, int g, int b, int a) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int l = LightTexture.FULL_BRIGHT;

        // -Z (North)
        quad(c, m, n, l, r, g, b, a, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        // +Z (South)
        quad(c, m, n, l, r, g, b, a, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
        // -X (West)
        quad(c, m, n, l, r, g, b, a, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
        // +X (East)
        quad(c, m, n, l, r, g, b, a, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        // +Y (Top)
        quad(c, m, n, l, r, g, b, a, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        // -Y (Bottom)
        quad(c, m, n, l, r, g, b, a, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
    }

    private static void quad(VertexConsumer c, Matrix4f m, Matrix3f n, int l, int r, int g, int b, int a,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vtx(c, m, n, l, ax, ay, az, 0.0F, 1.0F, r, g, b, a);
        vtx(c, m, n, l, bx, by, bz, 0.0F, 0.0F, r, g, b, a);
        vtx(c, m, n, l, cx, cy, cz, 1.0F, 0.0F, r, g, b, a);
        vtx(c, m, n, l, dx, dy, dz, 1.0F, 1.0F, r, g, b, a);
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
    public ResourceLocation getTextureLocation(ToriiLaserEntity entity) {
        return WHITE_TEX;
    }
}
