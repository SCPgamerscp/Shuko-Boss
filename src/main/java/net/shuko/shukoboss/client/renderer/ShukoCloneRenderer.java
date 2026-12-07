package net.shuko.shukoboss.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.shuko.shukoboss.client.model.ShukoModel;
import net.shuko.shukoboss.client.model.ShukoModelConfig;
import net.shuko.shukoboss.entity.ShukoCloneEntity;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.object.Color;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

import javax.annotation.Nullable;

/**
 * Semi-transparent foxfire-tinted GeckoLib renderer for Shuko's Shadow Clones (妖狐の影分身).
 */
public class ShukoCloneRenderer extends GeoEntityRenderer<ShukoCloneEntity> {

    public ShukoCloneRenderer(EntityRendererProvider.Context context) {
        super(context, new ShukoModel<>());
        this.shadowRadius = 0.25F;

        this.addRenderLayer(new BlockAndItemGeoLayer<>(this) {
            @Nullable
            @Override
            protected ItemStack getStackForBone(GeoBone bone, ShukoCloneEntity animatable) {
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
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, ShukoCloneEntity animatable) {
                return bone.getName().equals(ShukoModelConfig.get().leftHandBone())
                        ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                        : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack poseStack, GeoBone bone, ItemStack stack, ShukoCloneEntity animatable,
                                              MultiBufferSource bufferSource, float partialTick, int packedLight, int packedOverlay) {
                poseStack.translate(0.0, -0.0625, -0.1);
                poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
                super.renderStackForBone(poseStack, bone, stack, animatable, bufferSource, partialTick, packedLight, packedOverlay);
            }
        });
    }

    @Override
    public RenderType getRenderType(ShukoCloneEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(ShukoCloneEntity animatable, float partialTick, int packedLight) {
        float pulse = 0.45F + 0.10F * (float) Math.sin((animatable.tickCount + partialTick) * 0.25F);
        return Color.ofRGBA(0.72F, 0.88F, 1.0F, pulse);
    }

    @Override
    protected int getBlockLightLevel(ShukoCloneEntity entity, BlockPos pos) {
        return 13;
    }

    @Override
    public void render(ShukoCloneEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        float scale = ShukoModelConfig.get().scale();
        this.scaleWidth = scale;
        this.scaleHeight = scale;
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}
