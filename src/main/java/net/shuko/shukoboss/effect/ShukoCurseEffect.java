package net.shuko.shukoboss.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.shuko.shukoboss.registry.ModEffects;

/**
 * 酒狐の呪い (Shuko's Curse).
 * <p>
 * Multiplies poison damage and every fire damage (burning, lava, Severe Burn, foxfire ...) taken by
 * {@code amplifier + 2} (Lv1 = x2, Lv2 = x3, Lv3 = x4) on both players and mobs.
 * If the cursed target is poison-immune (such as undead or spiders) and therefore could not receive
 * vanilla Poison, Shuko's Curse itself deals equivalent spiritual-poison pulses so the curse works on all mobs.
 * Curable with milk. Particle colour: purple miasma.
 */
public class ShukoCurseEffect extends MobEffect {
    public static final int COLOR = 0x8E2DE2;
    private static final String TAG_CURSE_POISON_TICK = "shuko_boss:curse_poison_tick";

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

    public static boolean isCursePoisonTick(LivingEntity entity) {
        return entity.getPersistentData().getBoolean(TAG_CURSE_POISON_TICK);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) {
            return;
        }
        // Fallback spiritual poison tick for mobs immune to vanilla Poison (undead, spiders, etc.)
        if (!entity.hasEffect(MobEffects.POISON) && (entity.isInvertedHealAndHarm() || !entity.canBeAffected(new MobEffectInstance(MobEffects.POISON)))) {
            if (entity.getHealth() > 1.0F) {
                entity.getPersistentData().putBoolean(TAG_CURSE_POISON_TICK, true);
                try {
                    entity.hurt(entity.damageSources().magic(), 1.0F);
                } finally {
                    entity.getPersistentData().remove(TAG_CURSE_POISON_TICK);
                }
            }
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 12 == 0;
    }
}
