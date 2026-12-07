package net.shuko.shukoboss.effect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * 大火傷 (Severe Burn).
 * <p>
 * Deals the same damage as swimming in lava (4 damage every 0.5 s) for its duration.
 * Uses the vanilla {@code minecraft:lava} damage type, which is tagged {@code #minecraft:is_fire},
 * so Fire Resistance (and fire immune mobs) are completely unaffected.
 * Each extra level adds +2 damage per pulse (used by the Inari's Blessing stacking).
 * Particle colour: orange flame with a blue core.
 */
public class SevereBurnEffect extends MobEffect {
    public static final int COLOR = 0xFF6A00;
    public static final int INTERVAL_TICKS = 10;
    public static final float BASE_DAMAGE = 4.0F;

    public SevereBurnEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) {
            return;
        }
        if (entity.hasEffect(MobEffects.FIRE_RESISTANCE) || entity.fireImmune()) {
            return; // fully negated by fire resistance
        }
        entity.hurt(entity.damageSources().lava(), BASE_DAMAGE + 2.0F * amplifier);
        if (entity.level() instanceof ServerLevel server) {
            double w = entity.getBbWidth() * 0.5;
            double h = entity.getBbHeight();
            server.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + h * 0.5, entity.getZ(),
                    6, w, h * 0.35, w, 0.02);
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, entity.getX(), entity.getY() + h * 0.3, entity.getZ(),
                    3, w, h * 0.25, w, 0.01);
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % INTERVAL_TICKS == 0;
    }
}
