package net.shuko.shukoboss.event;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.shuko.shukoboss.effect.InariBlessingEffect;
import net.shuko.shukoboss.effect.ShukoCurseEffect;
import net.shuko.shukoboss.effect.StunEffect;
import net.shuko.shukoboss.entity.ShukoEntity;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModItems;

/**
 * Forge-bus gameplay hooks:
 * <ul>
 *     <li>スタン (Stun): outgoing damage cancellation (melee / bow / projectiles) for both players &amp; mobs, jump disabling, and 5s immunity cooldown</li>
 *     <li>酒狐の呪い damage amplification (poison &amp; every fire damage type) for players &amp; mobs (including undead via poison bypass)</li>
 *     <li>稲荷の加護 on-hit debuff stacking for every attack of a blessed entity</li>
 *     <li>狐の御神酒 drop from vanilla foxes</li>
 * </ul>
 */
public class CommonEvents {

    private static boolean isStunnedSource(DamageSource source) {
        if (source.getEntity() instanceof LivingEntity attacker && attacker.hasEffect(ModEffects.STUN.get())) {
            return true;
        }
        return source.getDirectEntity() instanceof LivingEntity direct && direct.hasEffect(ModEffects.STUN.get());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLivingAttack(LivingAttackEvent event) {
        if (isStunnedSource(event.getSource())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();

        // ---- スタン : cancel all damage (melee / bow / any projectile) dealt by a stunned player or mob to 0
        if (isStunnedSource(source)) {
            event.setAmount(0.0F);
            event.setCanceled(true);
            return;
        }

        if (victim.level().isClientSide) {
            return;
        }

        // ---- 酒狐の呪い : x2 / x3 / x4 poison and fire damage on both players and mobs
        MobEffectInstance curse = victim.getEffect(ModEffects.SHUKO_CURSE.get());
        if (curse != null) {
            boolean fire = source.is(DamageTypeTags.IS_FIRE); // burning, in_fire, lava (Severe Burn), foxfire, fireballs ...
            boolean poison = source.is(DamageTypes.MAGIC) && source.getEntity() == null && source.getDirectEntity() == null
                    && (victim.hasEffect(MobEffects.POISON) || ShukoCurseEffect.isCursePoisonTick(victim))
                    && Math.abs(event.getAmount() - 1.0F) < 0.01F;
            if (fire || poison) {
                event.setAmount(event.getAmount() * ShukoCurseEffect.multiplier(curse.getAmplifier()));
            }
        }

        // ---- 稲荷の加護 : every hit (melee / arrows / any projectile) stacks Shuko's debuffs (plus Stun on escalation)
        Entity attacker = source.getEntity();
        if (attacker instanceof LivingEntity livingAttacker && attacker != victim && livingAttacker.hasEffect(ModEffects.INARI_BLESSING.get())) {
            InariBlessingEffect.stackOn(victim, livingAttacker);
        }
    }

    @SubscribeEvent
    public void onLivingJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.hasEffect(ModEffects.STUN.get())) {
            Vec3 dm = entity.getDeltaMovement();
            entity.setDeltaMovement(0.0, Math.min(0.0, dm.y), 0.0);
        }
    }

    @SubscribeEvent
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide && (entity.hasEffect(ModEffects.STUN.get())
                || entity.getPersistentData().contains(StunEffect.TAG_IMMUNITY_TICKS)
                || entity.getPersistentData().getBoolean(StunEffect.TAG_WAS_STUNNED))) {
            StunEffect.tickImmunityState(entity);
        }
    }

    @SubscribeEvent
    public void onEffectApplicable(MobEffectEvent.Applicable event) {
        MobEffectInstance inst = event.getEffectInstance();
        if (inst != null && inst.getEffect() == ModEffects.STUN.get()) {
            LivingEntity entity = event.getEntity();
            // Stun works on all players and mobs, except Shuko herself ("ボスのスタンギミックは不要")
            if (entity instanceof ShukoEntity || StunEffect.isImmune(entity) || entity.hasEffect(ModEffects.STUN.get())) {
                event.setResult(Event.Result.DENY);
            } else {
                event.setResult(Event.Result.ALLOW);
            }
        } else if (inst != null && (inst.getEffect() == ModEffects.SHUKO_CURSE.get() || inst.getEffect() == ModEffects.SEVERE_BURN.get())) {
            // Ensure custom debuffs apply even to mobs that override canBeAffected (e.g. spiders/wither/undead)
            if (!(event.getEntity() instanceof ShukoEntity)) {
                event.setResult(Event.Result.ALLOW);
            }
        }
    }

    @SubscribeEvent
    public void onEffectExpired(MobEffectEvent.Expired event) {
        LivingEntity entity = event.getEntity();
        MobEffectInstance inst = event.getEffectInstance();
        if (!entity.level().isClientSide && inst != null && inst.getEffect() == ModEffects.STUN.get()) {
            StunEffect.grantImmunity(entity);
        }
    }

    @SubscribeEvent
    public void onEffectRemoved(MobEffectEvent.Remove event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide && event.getEffect() == ModEffects.STUN.get() && entity.hasEffect(ModEffects.STUN.get())) {
            StunEffect.grantImmunity(entity);
        }
    }

    @SubscribeEvent
    public void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Fox fox) || fox.level().isClientSide) {
            return;
        }
        int count = 1 + (event.getLootingLevel() > 0 ? fox.getRandom().nextInt(event.getLootingLevel() + 1) : 0);
        ItemEntity drop = new ItemEntity(fox.level(), fox.getX(), fox.getY() + 0.5, fox.getZ(),
                new ItemStack(ModItems.FOX_SACRED_SAKE.get(), count));
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }
}
