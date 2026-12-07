package net.shuko.shukoboss.effect;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.shuko.shukoboss.entity.ShukoEntity;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModSounds;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * スタン (Stun) - binding debuff effective on both players and mobs (excluding Shuko herself), curable with milk.
 * <ul>
 *     <li>Sets {@link Attributes#MOVEMENT_SPEED} and {@link Attributes#ATTACK_DAMAGE} to 0 via {@code MULTIPLY_TOTAL -1.0}.</li>
 *     <li>Stops mob navigation / using-item actions, disables jumping, and cancels all outgoing damage (melee, bow, projectiles) to 0.</li>
 *     <li>Grants a 5-second ({@code 100 ticks}) stun-immunity cooldown upon expiration or removal to prevent stun-locking.</li>
 *     <li>Emits yellow-to-purple spiritual binding particles while active.</li>
 * </ul>
 */
public class StunEffect extends MobEffect {
    public static final int COLOR = 0xC454FF;
    public static final int IMMUNITY_COOLDOWN_TICKS = 5 * 20;

    public static final String MOVEMENT_MODIFIER_UUID = "9b4d7c12-3f8a-4e21-b6c5-8d2e1a4f9011";
    public static final String ATTACK_MODIFIER_UUID = "9b4d7c12-3f8a-4e21-b6c5-8d2e1a4f9012";

    public static final String TAG_WAS_STUNNED = "shuko_boss:was_stunned";
    public static final String TAG_IMMUNITY_TICKS = "shuko_boss:stun_immunity_ticks";

    public static final DustParticleOptions BIND_YELLOW =
            new DustParticleOptions(new Vector3f(1.0F, 0.86F, 0.20F), 1.15F);
    public static final DustParticleOptions BIND_PURPLE =
            new DustParticleOptions(new Vector3f(0.68F, 0.22F, 0.96F), 1.15F);

    public StunEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, MOVEMENT_MODIFIER_UUID, -1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL);
        this.addAttributeModifier(Attributes.ATTACK_DAMAGE, ATTACK_MODIFIER_UUID, -1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
        return -1.0D;
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        entity.setSprinting(false);
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setZza(0.0F);
            mob.setXxa(0.0F);
            mob.setYya(0.0F);
            if (mob.isUsingItem()) {
                mob.stopUsingItem();
            }
            if (mob.hurtTime == 0) {
                Vec3 dm = mob.getDeltaMovement();
                mob.setDeltaMovement(0.0, Math.min(0.0, dm.y), 0.0);
            }
        }
        if (entity.level() instanceof ServerLevel server) {
            entity.getPersistentData().putBoolean(TAG_WAS_STUNNED, true);
            if (entity.tickCount % 3 == 0) {
                spawnBindingParticles(server, entity, 4);
            }
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return true;
    }

    /**
     * Attempts to stun a target entity (player or mob, except Shuko herself) if they are neither already stunned
     * nor within the 5-second post-stun immunity window.
     */
    public static boolean applyToTarget(@Nullable LivingEntity target, int durationTicks, @Nullable Entity source) {
        if (target == null || target.level().isClientSide || !target.isAlive() || target.isSpectator() || target instanceof ShukoEntity) {
            return false;
        }
        if (isImmune(target) || target.hasEffect(ModEffects.STUN.get())) {
            return false;
        }
        boolean applied = target.addEffect(new MobEffectInstance(ModEffects.STUN.get(), durationTicks, 0, false, true, true), source);
        if (applied) {
            target.getPersistentData().putBoolean(TAG_WAS_STUNNED, true);
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
                if (mob.isUsingItem()) {
                    mob.stopUsingItem();
                }
            }
            target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    ModSounds.SHUKO_STUN_HIT.get(), SoundSource.HOSTILE, 1.2F, 1.0F);
            if (target.level() instanceof ServerLevel server) {
                spawnBindingParticles(server, target, 12);
            }
        }
        return applied;
    }

    public static boolean applyToPlayer(@Nullable LivingEntity target, int durationTicks, @Nullable Entity source) {
        return applyToTarget(target, durationTicks, source);
    }

    public static boolean isImmune(LivingEntity entity) {
        return entity.getPersistentData().getInt(TAG_IMMUNITY_TICKS) > 0;
    }

    public static void grantImmunity(LivingEntity entity) {
        CompoundTag tag = entity.getPersistentData();
        tag.putBoolean(TAG_WAS_STUNNED, false);
        tag.putInt(TAG_IMMUNITY_TICKS, IMMUNITY_COOLDOWN_TICKS);
    }

    public static void tickImmunityState(LivingEntity entity) {
        if (entity.level().isClientSide) {
            return;
        }
        CompoundTag tag = entity.getPersistentData();
        if (entity.hasEffect(ModEffects.STUN.get())) {
            tag.putBoolean(TAG_WAS_STUNNED, true);
            return;
        }
        if (tag.getBoolean(TAG_WAS_STUNNED)) {
            grantImmunity(entity);
            return;
        }
        int remaining = tag.getInt(TAG_IMMUNITY_TICKS);
        if (remaining > 0) {
            tag.putInt(TAG_IMMUNITY_TICKS, remaining - 1);
            if (remaining - 1 <= 0) {
                tag.remove(TAG_IMMUNITY_TICKS);
                tag.remove(TAG_WAS_STUNNED);
            }
        }
    }

    public static void spawnBindingParticles(ServerLevel server, LivingEntity entity, int points) {
        double r = Math.max(0.45, entity.getBbWidth() * 0.75);
        double h = entity.getBbHeight();
        double baseAngle = entity.tickCount * 0.35;
        for (int i = 0; i < points; i++) {
            double a = baseAngle + (Math.PI * 2.0 * i / points);
            double x = entity.getX() + Math.cos(a) * r;
            double z = entity.getZ() + Math.sin(a) * r;
            server.sendParticles(i % 2 == 0 ? BIND_YELLOW : BIND_PURPLE, x, entity.getY() + h * 0.55, z, 1, 0.02, 0.08, 0.02, 0.0);
            double hx = entity.getX() + Math.cos(-a * 1.3) * (r * 0.65);
            double hz = entity.getZ() + Math.sin(-a * 1.3) * (r * 0.65);
            server.sendParticles(i % 2 == 0 ? BIND_PURPLE : BIND_YELLOW, hx, entity.getY() + h + 0.2, hz, 1, 0.01, 0.01, 0.01, 0.0);
        }
        server.sendParticles(ParticleTypes.WITCH, entity.getX(), entity.getY() + h * 0.5, entity.getZ(), 2, r * 0.5, h * 0.3, r * 0.5, 0.01);
    }
}
