package net.shuko.shukoboss.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.shuko.shukoboss.registry.ModDamageTypes;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;
import net.shuko.shukoboss.registry.ModSounds;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 酒溜まり (Bewitched Sake Puddle) - 4-block radius purple-to-amber zone placed at players' feet.
 * Inflicts Slowness II while stepped on, then erupts into a blue foxfire pillar when Shuko plunges
 * her Netherite Sword into the ground after 3 seconds (22 damage + Severe Burn 20s + knockback).
 */
public class SakePuddleEntity extends Entity {
    public static final float RADIUS = 4.0F;
    public static final int FUSE_TICKS = 3 * 20;
    public static final int ERUPTION_TICKS = 14;
    public static final float EXPLOSION_DAMAGE = 22.0F;
    public static final int SLOWNESS_AMPLIFIER = 1; // Slowness II

    private static final DustParticleOptions SAKE_PURPLE =
            new DustParticleOptions(new Vector3f(0.60F, 0.16F, 0.90F), 1.35F);
    private static final DustParticleOptions SAKE_AMBER =
            new DustParticleOptions(new Vector3f(1.0F, 0.72F, 0.14F), 1.35F);

    private static final EntityDataAccessor<Boolean> DATA_DETONATED =
            SynchedEntityData.defineId(SakePuddleEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID ownerId;
    @Nullable
    private LivingEntity cachedOwner;
    private int detonatedAge;

    public SakePuddleEntity(EntityType<? extends SakePuddleEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SakePuddleEntity(Level level, LivingEntity owner) {
        this(ModEntities.SAKE_PUDDLE.get(), level);
        this.setOwner(owner);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_DETONATED, false);
    }

    public void setOwner(@Nullable LivingEntity owner) {
        this.cachedOwner = owner;
        this.ownerId = owner == null ? null : owner.getUUID();
    }

    @Nullable
    public UUID getOwnerId() {
        return this.ownerId;
    }

    @Nullable
    public LivingEntity getOwner() {
        if (this.cachedOwner != null && !this.cachedOwner.isRemoved()) {
            return this.cachedOwner;
        }
        if (this.ownerId != null && this.level() instanceof ServerLevel server) {
            Entity e = server.getEntity(this.ownerId);
            if (e instanceof LivingEntity living) {
                this.cachedOwner = living;
                return living;
            }
        }
        return null;
    }

    public boolean isDetonated() {
        return this.entityData.get(DATA_DETONATED);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isDetonated()) {
            this.detonatedAge++;
            if (this.level().isClientSide) {
                for (int i = 0; i < 16; i++) {
                    double r = RADIUS * Math.sqrt(this.random.nextDouble());
                    double a = this.random.nextDouble() * Math.PI * 2.0;
                    this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            this.getX() + Math.cos(a) * r,
                            this.getY() + this.random.nextDouble() * 5.0,
                            this.getZ() + Math.sin(a) * r,
                            0.0, 0.25 + this.random.nextDouble() * 0.25, 0.0);
                }
            } else if (this.detonatedAge >= ERUPTION_TICKS) {
                this.discard();
            }
            return;
        }

        if (this.level().isClientSide) {
            // Purple-to-amber swirling sake vapours + perimeter warning ring
            for (int i = 0; i < 6; i++) {
                double r = RADIUS * Math.sqrt(this.random.nextDouble());
                double a = this.random.nextDouble() * Math.PI * 2.0;
                DustParticleOptions dust = (i % 2 == 0) ? SAKE_PURPLE : SAKE_AMBER;
                this.level().addParticle(dust, this.getX() + Math.cos(a) * r, this.getY() + 0.08,
                        this.getZ() + Math.sin(a) * r, 0.0, 0.03, 0.0);
            }
            double ringAngle = (this.tickCount * 0.22) % (Math.PI * 2.0);
            for (int k = 0; k < 4; k++) {
                double a = ringAngle + k * (Math.PI * 0.5);
                this.level().addParticle(k % 2 == 0 ? SAKE_AMBER : SAKE_PURPLE,
                        this.getX() + Math.cos(a) * RADIUS, this.getY() + 0.12,
                        this.getZ() + Math.sin(a) * RADIUS, 0.0, 0.02, 0.0);
            }
            if (this.tickCount > FUSE_TICKS - 18 && this.tickCount % 2 == 0) {
                double r = RADIUS * this.random.nextDouble();
                double a = this.random.nextDouble() * Math.PI * 2.0;
                this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        this.getX() + Math.cos(a) * r, this.getY() + 0.1,
                        this.getZ() + Math.sin(a) * r, 0.0, 0.08, 0.0);
            }
            return;
        }

        // Server side: Slowness II while stepping in the puddle
        if (this.tickCount % 4 == 0) {
            List<LivingEntity> stepping = this.findTargetsInCylinder(1.8);
            for (LivingEntity victim : stepping) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, SLOWNESS_AMPLIFIER, false, true, true), this.getOwner());
            }
        }

        // Safety fallback if owner disappeared or failed to trigger within grace window
        LivingEntity owner = this.getOwner();
        if (owner != null && !owner.isAlive()) {
            this.discard();
        } else if (this.tickCount >= FUSE_TICKS + 16) {
            detonateBatch(List.of(this), owner);
        }
    }

    public List<LivingEntity> findTargetsInCylinder(double maxHeight) {
        AABB box = new AABB(this.getX() - RADIUS, this.getY() - 1.2, this.getZ() - RADIUS,
                this.getX() + RADIUS, this.getY() + maxHeight, this.getZ() + RADIUS);
        double rSqr = RADIUS * RADIUS;
        return this.level().getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!e.isAlive() || e.isSpectator() || ShukoEntity.isShukoAlly(e)) {
                return false;
            }
            double dx = e.getX() - this.getX();
            double dz = e.getZ() - this.getZ();
            return dx * dx + dz * dz <= rSqr;
        });
    }

    /**
     * Simultaneously detonates a batch of sake puddles into blue foxfire pillars.
     * Overlapping puddles hit each caught target once for 22 damage + Severe Burn (20s) + knockback.
     */
    public static void detonateBatch(Collection<SakePuddleEntity> puddles, @Nullable LivingEntity owner) {
        Set<UUID> damagedVictims = new HashSet<>();
        for (SakePuddleEntity puddle : puddles) {
            if (puddle.isRemoved() || puddle.isDetonated() || puddle.level().isClientSide) {
                continue;
            }
            puddle.triggerPillarVisuals();
            for (LivingEntity victim : puddle.findTargetsInCylinder(6.0)) {
                if (!damagedVictims.add(victim.getUUID())) {
                    continue;
                }
                DamageSource source = ModDamageTypes.source(puddle.level(), ModDamageTypes.SHUKO_SPIRIT, puddle, owner);
                victim.hurt(source, EXPLOSION_DAMAGE);
                if (victim.isAlive()) {
                    victim.addEffect(new MobEffectInstance(ModEffects.SEVERE_BURN.get(), ShukoEntity.SEVERE_BURN_TICKS, 0), owner);
                    Vec3 away = victim.position().subtract(puddle.position());
                    Vec3 horiz = new Vec3(away.x, 0.0, away.z);
                    horiz = horiz.lengthSqr() < 1.0E-4
                            ? new Vec3(puddle.random.nextDouble() - 0.5, 0.0, puddle.random.nextDouble() - 0.5).normalize()
                            : horiz.normalize();
                    Vec3 cur = victim.getDeltaMovement();
                    victim.setDeltaMovement(cur.x * 0.3 + horiz.x * 1.15, Math.max(cur.y, 0.58), cur.z * 0.3 + horiz.z * 1.15);
                    victim.hasImpulse = true;
                    victim.hurtMarked = true;
                }
            }
        }
    }

    private void triggerPillarVisuals() {
        this.entityData.set(DATA_DETONATED, true);
        this.detonatedAge = 0;
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.SHUKO_SAKE_DETONATE.get(), SoundSource.HOSTILE, 2.0F, 0.95F + this.random.nextFloat() * 0.15F);
        if (this.level() instanceof ServerLevel server) {
            for (int layer = 0; layer < 6; layer++) {
                double y = this.getY() + 0.3 + layer * 1.0;
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), y, this.getZ(),
                        28, RADIUS * 0.55, 0.45, RADIUS * 0.55, 0.06);
            }
            server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 1.0, this.getZ(),
                    18, RADIUS * 0.5, 1.2, RADIUS * 0.5, 0.05);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }
        this.entityData.set(DATA_DETONATED, tag.getBoolean("Detonated"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
        tag.putBoolean("Detonated", this.isDetonated());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
