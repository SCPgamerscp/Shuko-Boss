package net.shuko.shukoboss.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.shuko.shukoboss.client.model.ShukoModel;
import net.shuko.shukoboss.client.model.ShukoModelConfig;
import net.shuko.shukoboss.entity.ShukoEntity;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

import javax.annotation.Nullable;

/**
 * GeckoLib 4 renderer for Shuko; attaches the held Netherite Sword / Bow to YSM's
 * {@code RightHandLocator} / {@code LeftHandLocator} bones using YSM's hand transform.
 */
public class ShukoRenderer extends GeoEntityRenderer<ShukoEntity> {

    public ShukoRenderer(EntityRendererProvider.Context context) {
        super(context, new ShukoModel<>());
        this.shadowRadius = 0.5F;

        this.addRenderLayer(new BlockAndItemGeoLayer<>(this) {
            @Nullable
            @Override
            protected ItemStack getStackForBone(GeoBone bone, ShukoEntity animatable) {
                ShukoModelConfig config = ShukoModelConfig.get();
                ItemStack stack = null;
                if (bone.getName().equals(config.rightHandBone())) {
                    stack = animatable.getMainHandItem();
                } else if (bone.getName().equals(config.leftHandBone())) {
                    stack = animatable.getOffhandItem();
                }
                return stack == null || stack.isEmpty() ? null : stack;
            }

            @Override
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, ShukoEntity animatable) {
                return bone.getName().equals(ShukoModelConfig.get().leftHandBone())
                        ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                        : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack poseStack, GeoBone bone, ItemStack stack, ShukoEntity animatable,
                                              MultiBufferSource bufferSource, float partialTick, int packedLight, int packedOverlay) {
                // Exact hand locator offset & rotation from YesSteveModel's CustomPlayerItemInHandLayer
                poseStack.translate(0.0, -0.0625, -0.1);
                poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
                super.renderStackForBone(poseStack, bone, stack, animatable, bufferSource, partialTick, packedLight, packedOverlay);
            }
        });
    }

    @Override
    public void render(ShukoEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        float scale = ShukoModelConfig.get().scale();
        this.scaleWidth = scale;
        this.scaleHeight = scale;
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}
