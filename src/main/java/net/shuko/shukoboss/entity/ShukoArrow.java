package net.shuko.shukoboss.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Homing arrow fired in a fan by Shuko's bow barrage. Deals a fixed 12 damage and applies
 * Poison V + Shuko's Curse on hit. Never drops as an item and never breaks blocks.
 */
public class ShukoArrow extends AbstractArrow {
    private static final int MAX_LIFE = 200;
    private static final double TURN_RATE = 0.16;

    @Nullable
    private UUID homingTargetId;
    @Nullable
    private LivingEntity homingTarget;
    private int life;

    public ShukoArrow(EntityType<? extends ShukoArrow> type, Level level) {
        super(type, level);
        this.init();
    }

    public ShukoArrow(Level level, LivingEntity shooter) {
        super(ModEntities.SHUKO_ARROW.get(), shooter, level);
        this.init();
    }

    private void init() {
        this.setNoGravity(true);
        this.pickup = Pickup.DISALLOWED;
        this.setBaseDamage(ShukoEntity.ARROW_DAMAGE);
    }

    public void setHomingTarget(@Nullable LivingEntity target) {
        this.homingTarget = target;
        this.homingTargetId = target == null ? null : target.getUUID();
    }

    @Nullable
    private LivingEntity resolveTarget() {
        if (this.homingTarget == null && this.homingTargetId != null && this.level() instanceof ServerLevel server) {
            Entity e = server.getEntity(this.homingTargetId);
            if (e instanceof LivingEntity living) {
                this.homingTarget = living;
            }
        }
        return this.homingTarget;
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide && !this.inGround) {
            this.life++;
            if (this.life > MAX_LIFE) {
                this.discard();
                return;
            }
            LivingEntity target = this.resolveTarget();
            if (target != null && target.isAlive() && !target.isSpectator() && this.life > 3) {
                Vec3 aimPoint = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ());
                Vec3 current = this.getDeltaMovement();
                double speed = Math.max(current.length(), 1.0);
                Vec3 desired = aimPoint.subtract(this.position()).normalize().scale(speed);
                Vec3 steered = current.add(desired.subtract(current).scale(TURN_RATE)).normalize().scale(speed);
                this.setDeltaMovement(steered);
                this.hasImpulse = true;
            }
        }
        super.tick();
        if (this.level().isClientSide && !this.inGround) {
            this.level().addParticle(ParticleTypes.FLAME, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            if (this.random.nextInt(3) == 0) {
                this.level().addParticle(ParticleTypes.WITCH, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
            }
        }
        if (this.inGround && this.inGroundTime > 20) {
            this.discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity hit = result.getEntity();
        Entity owner = this.getOwner();
        if (hit == owner || ShukoEntity.isShukoAlly(hit)) {
            return;
        }
        DamageSource source = this.damageSources().arrow(this, owner == null ? this : owner);
        boolean hurt = hit.hurt(source, ShukoEntity.ARROW_DAMAGE);
        if (hit instanceof LivingEntity living && (hurt || (!living.isInvulnerableTo(source) && !living.isDamageSourceBlocked(source)))) {
            if (owner instanceof ShukoEntity shuko) {
                shuko.applyShukoDebuffs(living);
            } else if (owner instanceof ShukoCloneEntity clone) {
                clone.applyCloneDebuffs(living);
            } else {
                living.addEffect(new MobEffectInstance(MobEffects.POISON, ShukoEntity.POISON_TICKS, ShukoEntity.POISON_AMPLIFIER));
                living.addEffect(new MobEffectInstance(ModEffects.SHUKO_CURSE.get(), ShukoEntity.CURSE_TICKS, 0));
                living.setSecondsOnFire(ShukoEntity.FIRE_SECONDS);
            }
        }
        this.playSound(SoundEvents.ARROW_HIT, 1.0F, 1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
        this.discard();
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && !ShukoEntity.isShukoAlly(entity) && !(entity instanceof ShukoArrow);
    }

    @Override
    protected ItemStack getPickupItem() {
        return new ItemStack(Items.ARROW);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.homingTargetId != null) {
            tag.putUUID("HomingTarget", this.homingTargetId);
        }
        tag.putInt("Life", this.life);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("HomingTarget")) {
            this.homingTargetId = tag.getUUID("HomingTarget");
        }
        this.life = tag.getInt("Life");
    }
}
