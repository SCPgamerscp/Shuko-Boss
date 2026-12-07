package net.shuko.shukoboss.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.shuko.shukoboss.registry.ModEffects;

/**
 * 酒狐の呪い (Shuko's Curse).
 * <p>
 * Has no tick effect of its own. While active, poison damage and every fire damage
 * (burning, lava, Severe Burn, foxfire ...) taken is multiplied by {@code amplifier + 2}
 * (Lv1 = x2, Lv2 = x3, Lv3 = x4). The multiplication is done in
 * {@link net.shuko.shukoboss.event.CommonEvents}. Curable with milk (default curative item).
 * Particle colour: purple miasma.
 */
public class ShukoCurseEffect extends MobEffect {
    public static final int COLOR = 0x8E2DE2;

    public ShukoCurseEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    /** Damage multiplier for a given amplifier (0 = Lv1). */
    public static float multiplier(int amplifier) {
        return amplifier + 2.0F;
    }

    /** Returns the damage multiplier the entity currently suffers from, or 1 when not cursed. */
    public static float multiplierOf(LivingEntity entity) {
        MobEffectInstance instance = entity.getEffect(ModEffects.SHUKO_CURSE.get());
        return instance == null ? 1.0F : multiplier(instance.getAmplifier());
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return false;
    }
}
