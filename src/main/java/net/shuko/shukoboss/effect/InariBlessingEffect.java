package net.shuko.shukoboss.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.shuko.shukoboss.registry.ModEffects;

/**
 * 稲荷の加護 (Inari's Blessing) - granted for 10 minutes by eating Special Inari Sushi.
 * <p>
 * Every attack (melee, arrows, any projectile) applies Poison V, Severe Burn, Shuko's Curse, burning,
 * and Stun (2s, respecting the 5s stun-immunity cooldown so mobs &amp; players other than Shuko can be stunned)
 * to the victim. Each further hit increases both the level and the remaining duration of the stacking debuffs.
 */
public class InariBlessingEffect extends MobEffect {
    public static final int COLOR = 0xFFC83C;

    // Poison: starts at Lv5 (amp 4), +1 level / +5s per hit, duration up to 2 min
    private static final int POISON_BASE_TICKS = 600, POISON_BASE_AMP = 4, POISON_ADD_TICKS = 100, POISON_MAX_TICKS = 2400;
    // Severe Burn: starts at Lv1 / 20s
    private static final int BURN_BASE_TICKS = 400, BURN_BASE_AMP = 0, BURN_ADD_TICKS = 100, BURN_MAX_TICKS = 2400;
    // Shuko's Curse: starts at Lv1 / 60s
    private static final int CURSE_BASE_TICKS = 1200, CURSE_BASE_AMP = 0, CURSE_ADD_TICKS = 200, CURSE_MAX_TICKS = 6000;
    // Burning: starts at 5s, +3s per hit, up to 60s
    private static final int FIRE_BASE_TICKS = 100, FIRE_ADD_TICKS = 60, FIRE_MAX_TICKS = 1200;
    // Stun: 2s binding stun on mobs/targets (respects 5s immunity cooldown, never stuns Shuko)
    private static final int STUN_TICKS = 40;

    public InariBlessingEffect() {
        super(MobEffectCategory.BENEFICIAL, COLOR);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return false;
    }

    /**
     * Applies (or escalates) Shuko's debuffs (including Stun) on the victim of a blessed attacker.
     */
    public static void stackOn(LivingEntity victim, LivingEntity attacker) {
        stack(victim, attacker, MobEffects.POISON, POISON_BASE_TICKS, POISON_BASE_AMP, POISON_ADD_TICKS, POISON_MAX_TICKS);
        stack(victim, attacker, ModEffects.SEVERE_BURN.get(), BURN_BASE_TICKS, BURN_BASE_AMP, BURN_ADD_TICKS, BURN_MAX_TICKS);
        stack(victim, attacker, ModEffects.SHUKO_CURSE.get(), CURSE_BASE_TICKS, CURSE_BASE_AMP, CURSE_ADD_TICKS, CURSE_MAX_TICKS);
        StunEffect.applyToTarget(victim, STUN_TICKS, attacker);

        int fire = victim.getRemainingFireTicks();
        int newFire = fire <= 0 ? FIRE_BASE_TICKS : Math.min(fire + FIRE_ADD_TICKS, FIRE_MAX_TICKS);
        victim.setRemainingFireTicks(Math.max(fire, newFire));
    }

    static int nextAmplifier(int currentAmplifier, int baseAmplifier) {
        // 1.20.1 stores amplifiers in a signed byte. Do not downgrade command-applied effects.
        long next = (long) Math.max(currentAmplifier, baseAmplifier - 1) + 1;
        return (int) Math.max(currentAmplifier, Math.min(Byte.MAX_VALUE, next));
    }

    private static void stack(LivingEntity victim, LivingEntity attacker, MobEffect effect, int baseTicks, int baseAmp,
                              int addTicks, int maxTicks) {
        MobEffectInstance current = victim.getEffect(effect);
        int amp;
        int ticks;
        if (current == null) {
            amp = baseAmp;
            ticks = baseTicks;
        } else {
            amp = nextAmplifier(current.getAmplifier(), baseAmp);
            ticks = Math.min(Math.max(current.getDuration(), baseTicks) + addTicks, maxTicks);
        }
        // Remove first so a longer or stronger instance always replaces the old one cleanly.
        if (current != null) {
            victim.removeEffect(effect);
        }
        victim.addEffect(new MobEffectInstance(effect, ticks, amp), attacker);
    }
}
