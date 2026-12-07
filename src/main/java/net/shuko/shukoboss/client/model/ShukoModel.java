package net.shuko.shukoboss.client.model;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Items;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.molang.MolangParser;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 model loading the converted Yes Steve Model (YSM) {@code wine_fox} ("Wine Fox / 酒狐") geometry
 * and animations, and supplying YSM &amp; Bedrock Molang variables at render time for both Shuko and her Shadow Clones.
 */
public class ShukoModel<T extends Monster & GeoEntity> extends GeoModel<T> {
    @Override
    public ResourceLocation getModelResource(T animatable) {
        return ShukoModelConfig.get().model();
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return ShukoModelConfig.get().texture();
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return ShukoModelConfig.get().animation();
    }

    @Override
    public void applyMolangQueries(T animatable, double animTime) {
        super.applyMolangQueries(animatable, animTime);
        MolangParser parser = MolangParser.INSTANCE;

        // Bedrock queries used in YSM Wine Fox animations
        parser.setMemoizedValue("query.time_stamp", () -> animTime);
        parser.setMemoizedValue("query.head_x_rotation", animatable::getXRot);
        parser.setMemoizedValue("query.head_y_rotation", () -> Mth.wrapDegrees(animatable.yHeadRot - animatable.yBodyRot));
        parser.setMemoizedValue("query.body_x_rotation", () -> 0.0);
        parser.setMemoizedValue("query.body_y_rotation", () -> animatable.yBodyRot);
        parser.setMemoizedValue("query.hurt_time", () -> animatable.hurtTime);
        parser.setMemoizedValue("query.is_sneaking", () -> animatable.isCrouching() ? 1.0 : 0.0);
        parser.setMemoizedValue("query.is_sprinting", () -> animatable.isAggressive() ? 1.0 : 0.0);
        parser.setMemoizedValue("query.is_riding", () -> animatable.isPassenger() ? 1.0 : 0.0);
        parser.setMemoizedValue("query.is_swimming", () -> animatable.isSwimming() ? 1.0 : 0.0);
        parser.setMemoizedValue("query.is_sleeping", () -> animatable.isSleeping() ? 1.0 : 0.0);
        parser.setMemoizedValue("query.is_using_item", () -> animatable.isUsingItem() ? 1.0 : 0.0);
        parser.setMemoizedValue("query.main_hand_item_use_duration", () -> animatable.getTicksUsingItem() / 20.0);
        parser.setMemoizedValue("query.vertical_speed", () -> {
            double vy = animatable.getDeltaMovement().y * 20.0;
            // Guard against 0/0 in YSM jump expressions of the form `vy / math.abs(vy)`
            return Math.abs(vy) < 1.0E-4 ? 1.0E-4 : vy;
        });
        parser.setMemoizedValue("query.modified_move_speed", () -> animatable.walkAnimation.speed());
        parser.setMemoizedValue("query.modified_distance_moved", () -> animatable.walkAnimation.position());

        // YSM custom Molang variables (`ysm.*` and state variables)
        parser.setMemoizedValue("ysm.head_pitch", animatable::getXRot);
        parser.setMemoizedValue("ysm.head_yaw", () -> Mth.wrapDegrees(animatable.yHeadRot - animatable.yBodyRot));
        parser.setValue("ysm.food_level", () -> 20.0);
        parser.setMemoizedValue("ysm.has_helmet", () -> animatable.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 0.0 : 1.0);
        parser.setMemoizedValue("ysm.has_chest_plate", () -> animatable.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 0.0 : 1.0);
        parser.setMemoizedValue("ysm.has_leggings", () -> animatable.getItemBySlot(EquipmentSlot.LEGS).isEmpty() ? 0.0 : 1.0);
        parser.setMemoizedValue("ysm.has_boots", () -> animatable.getItemBySlot(EquipmentSlot.FEET).isEmpty() ? 0.0 : 1.0);
        parser.setMemoizedValue("ysm.has_elytra", () -> animatable.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA) ? 1.0 : 0.0);
        parser.setMemoizedValue("ysm.has_mainhand", () -> animatable.getMainHandItem().isEmpty() ? 0.0 : 1.0);
        parser.setMemoizedValue("ysm.has_offhand", () -> animatable.getOffhandItem().isEmpty() ? 0.0 : 1.0);
        parser.setMemoizedValue("ysm.is_sneak", () -> animatable.isCrouching() ? 1.0 : 0.0);
        parser.setMemoizedValue("ysm.is_passenger", () -> animatable.isPassenger() ? 1.0 : 0.0);
        parser.setMemoizedValue("ysm.is_sleep", () -> animatable.isSleeping() ? 1.0 : 0.0);
        parser.setMemoizedValue("ysm.is_swim", () -> animatable.isSwimming() ? 1.0 : 0.0);
        parser.setValue("ysm.first_person_mod", () -> 0.0);
        parser.setMemoizedValue("ysm.input_vertical", () -> animatable.walkAnimation.speed() > 0.05F ? 1.0 : 0.0);
        parser.setValue("ctrl.elytra_fly", () -> 0.0);
        parser.setValue("variable.roaming_a", () -> 0.0);
        parser.setValue("variable.exp", () -> 0.0);
        parser.setValue("variable.foxeye", () -> 0.0);
        parser.setValue("variable.player_size", () -> 1.0);
    }

    @Override
    public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        CoreGeoBone head = this.getAnimationProcessor().getBone(ShukoModelConfig.get().headBone());
        if (head != null && !animatable.isDeadOrDying()) {
            EntityModelData data = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
            if (data != null) {
                head.setRotX(data.headPitch() * Mth.DEG_TO_RAD);
                head.setRotY(data.netHeadYaw() * Mth.DEG_TO_RAD);
            }
        }
    }
}
