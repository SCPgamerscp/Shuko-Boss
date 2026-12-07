package net.shuko.shukoboss.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.shuko.shukoboss.registry.ModDamageTypes;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;
import net.shuko.shukoboss.registry.ModSounds;

/**
 * 狐火 (foxfire) - falls from the sky during 狐火の雨. On hit it applies 大火傷 (Severe Burn),
 * Poison V and Shuko's Curse. It never places fire or touches blocks (no terrain damage / spread).
 */
public class FoxfireProjectile extends Projectile {
    public static final float DAMAGE = 6.0F;
    private static final int MAX_LIFE = 100;

    public FoxfireProjectile(EntityType<? extends FoxfireProjectile> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public FoxfireProjectile(Level level, LivingEntity owner) {
        this(ModEntities.FOXFIRE.get(), level);
        this.setOwner(owner);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.tickCount > MAX_LIFE) {
            this.discard();
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this, hit)) {
            this.onHit(hit);
        }
        Vec3 motion = this.getDeltaMovement();
        this.setPos(this.getX() + motion.x, this.getY() + motion.y, this.getZ() + motion.z);
        this.setDeltaMovement(motion.x * 0.99, Math.max(motion.y - 0.02, -1.4), motion.z * 0.99);

        if (this.level().isClientSide) {
            this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.25, this.getZ(), 0.0, 0.03, 0.0);
            if (this.random.nextBoolean()) {
                this.level().addParticle(ParticleTypes.FLAME, this.getRandomX(0.4), this.getY() + 0.25, this.getRandomZ(0.4), 0.0, 0.02, 0.0);
            }
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && !ShukoEntity.isShukoAlly(entity) && !(entity instanceof FoxfireProjectile)
                && !(entity instanceof ShukoArrow);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide) {
            return;
        }
        Entity hit = result.getEntity();
        Entity owner = this.getOwner();
        hit.hurt(ModDamageTypes.source(this.level(), ModDamageTypes.FOXFIRE, this, owner), DAMAGE);
        if (hit instanceof LivingEntity living && living.isAlive()) {
            // Severe Burn is always applied on hit (Fire Resistance makes its damage harmless)
            living.addEffect(new MobEffectInstance(ModEffects.SEVERE_BURN.get(), ShukoEntity.SEVERE_BURN_TICKS, 0), owner);
            if (owner instanceof ShukoEntity shuko) {
                shuko.applyShukoDebuffs(living);
            } else {
                living.addEffect(new MobEffectInstance(MobEffects.POISON, ShukoEntity.POISON_TICKS, ShukoEntity.POISON_AMPLIFIER));
                living.addEffect(new MobEffectInstance(ModEffects.SHUKO_CURSE.get(), ShukoEntity.CURSE_TICKS, 0));
                living.setSecondsOnFire(ShukoEntity.FIRE_SECONDS);
            }
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide) {
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.2, this.getZ(), 12, 0.3, 0.2, 0.3, 0.05);
                server.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.2, this.getZ(), 2, 0.2, 0.1, 0.2, 0.0);
            }
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.FOXFIRE_IMPACT.get(), SoundSource.HOSTILE,
                    0.6F, 0.9F + this.random.nextFloat() * 0.3F);
            this.discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        // intentionally does nothing to the block: no fire, no destruction
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public float getLightLevelDependentMagicValue() {
        return 1.0F;
    }
}
