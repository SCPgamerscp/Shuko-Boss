package net.shuko.shukoboss.client.renderer;

import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.shuko.shukoboss.entity.ShukoArrow;

public class ShukoArrowRenderer extends ArrowRenderer<ShukoArrow> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/projectiles/spectral_arrow.png");

    public ShukoArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ShukoArrow entity) {
        return TEXTURE;
    }
}
