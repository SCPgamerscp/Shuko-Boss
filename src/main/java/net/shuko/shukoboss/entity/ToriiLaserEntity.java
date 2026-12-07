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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.shuko.shukoboss.registry.ModDamageTypes;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;
import net.shuko.shukoboss.registry.ModSounds;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 鳥居の結界・狐火レーザー (Torii Barrier: Foxfire Laser) - floating red shrine Torii gate deployed in Phase 2+.
 * Projects a 2-second sight-line telegraph before firing a piercing blue-white foxfire laser
 * (20 damage every 0.5s + Severe Burn 20s + Shuko's Curse 60s). Never breaks or ignites blocks.
 */
public class ToriiLaserEntity extends Entity {
    public static final int TELEGRAPH_TICKS = 40; // 2.0 seconds
    public static final int LASER_TICKS = 44;     // 2.2 seconds continuous irradiation
    public static final int TOTAL_LIFE = TELEGRAPH_TICKS + LASER_TICKS + 6;
    public static final float DAMAGE = 20.0F;
    public static final int HIT_INTERVAL_TICKS = 10; // 0.5 seconds
    public static final float MAX_RANGE = 36.0F;
    public static final double BEAM_HIT_RADIUS = 0.75;
    public static final double BEAM_ORIGIN_Y_OFFSET = 1.35;

    public static final String TAG_LAST_LASER_HIT = "shuko_boss:last_torii_laser_hit";

    private static final DustParticleOptions TORII_RED =
            new DustParticleOptions(new Vector3f(0.95F, 0.16F, 0.20F), 1.0F);
    private static final DustParticleOptions LASER_CYAN =
            new DustParticleOptions(new Vector3f(0.32F, 0.88F, 1.0F), 1.25F);

    private static final EntityDataAccessor<Float> DATA_AIM_YAW =
            SynchedEntityData.defineId(ToriiLaserEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH =
            SynchedEntityData.defineId(ToriiLaserEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_BEAM_LEN =
            SynchedEntityData.defineId(ToriiLaserEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(ToriiLaserEntity.class, EntityDataSerializers.INT);

    public static final int STATE_TELEGRAPH = 0;
    public static final int STATE_FIRING = 1;
    public static final int STATE_FADING = 2;

    @Nullable
    private UUID ownerId;
    @Nullable
    private LivingEntity cachedOwner;
    @Nullable
    private UUID targetId;
    @Nullable
    private LivingEntity cachedTarget;
    private int curseAmplifier = 1;

    public ToriiLaserEntity(EntityType<? extends ToriiLaserEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public ToriiLaserEntity(Level level, LivingEntity owner, @Nullable LivingEntity target, int curseAmplifier) {
        this(ModEntities.TORII_LASER.get(), level);
        this.ownerId = owner.getUUID();
        this.cachedOwner = owner;
        if (target != null) {
            this.targetId = target.getUUID();
            this.cachedTarget = target;
            this.aimDirectlyAt(target);
        }
        this.curseAmplifier = Mth.clamp(curseAmplifier, 0, 4);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_AIM_YAW, 0.0F);
        this.entityData.define(DATA_AIM_PITCH, 0.0F);
        this.entityData.define(DATA_BEAM_LEN, MAX_RANGE);
        this.entityData.define(DATA_STATE, STATE_TELEGRAPH);
    }

    public float getAimYaw() {
        return this.entityData.get(DATA_AIM_YAW);
    }

    public float getAimPitch() {
        return this.entityData.get(DATA_AIM_PITCH);
    }

    public float getBeamLength() {
        return this.entityData.get(DATA_BEAM_LEN);
    }

    public int getLaserState() {
        return this.entityData.get(DATA_STATE);
    }

    public Vec3 getBeamOrigin() {
        return new Vec3(this.getX(), this.getY() + BEAM_ORIGIN_Y_OFFSET, this.getZ());
    }

    public Vec3 getAimDirection() {
        float yawRad = this.getAimYaw() * Mth.DEG_TO_RAD;
        float pitchRad = this.getAimPitch() * Mth.DEG_TO_RAD;
        float cosPitch = Mth.cos(pitchRad);
        return new Vec3(-Mth.sin(yawRad) * cosPitch, -Mth.sin(pitchRad), Mth.cos(yawRad) * cosPitch).normalize();
    }

    private void aimDirectlyAt(LivingEntity target) {
        Vec3 diff = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0).subtract(this.getBeamOrigin());
        if (diff.lengthSqr() < 1.0E-5) {
            return;
        }
        double horiz = Math.hypot(diff.x, diff.z);
        float yaw = (float) (Mth.atan2(-diff.x, diff.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (Mth.atan2(-diff.y, horiz) * Mth.RAD_TO_DEG);
        this.entityData.set(DATA_AIM_YAW, yaw);
        this.entityData.set(DATA_AIM_PITCH, pitch);
        this.setYRot(yaw);
    }

    private void steerAimTowards(LivingEntity target, float maxTurnDeg) {
        Vec3 diff = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0).subtract(this.getBeamOrigin());
        if (diff.lengthSqr() < 1.0E-5) {
            return;
        }
        double horiz = Math.hypot(diff.x, diff.z);
        float desiredYaw = (float) (Mth.atan2(-diff.x, diff.z) * Mth.RAD_TO_DEG);
        float desiredPitch = (float) (Mth.atan2(-diff.y, horiz) * Mth.RAD_TO_DEG);
        float newYaw = Mth.approachDegrees(this.getAimYaw(), desiredYaw, maxTurnDeg);
        float newPitch = Mth.approachDegrees(this.getAimPitch(), desiredPitch, maxTurnDeg);
        this.entityData.set(DATA_AIM_YAW, newYaw);
        this.entityData.set(DATA_AIM_PITCH, newPitch);
        this.setYRot(newYaw);
    }

    @Nullable
    private LivingEntity resolveOwner() {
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

    @Nullable
    private LivingEntity resolveTarget() {
        if (this.cachedTarget != null && this.cachedTarget.isAlive() && !this.cachedTarget.isSpectator()) {
            return this.cachedTarget;
        }
        if (this.targetId != null && this.level() instanceof ServerLevel server) {
            Entity e = server.getEntity(this.targetId);
            if (e instanceof LivingEntity living && living.isAlive() && !living.isSpectator()) {
                this.cachedTarget = living;
                return living;
            }
        }
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            if (this.random.nextInt(2) == 0) {
                this.level().addParticle(TORII_RED, this.getRandomX(1.2), this.getY() + this.random.nextDouble() * 2.6,
                        this.getRandomZ(1.2), 0.0, 0.02, 0.0);
            }
            if (this.getLaserState() == STATE_FIRING) {
                Vec3 origin = this.getBeamOrigin();
                Vec3 dir = this.getAimDirection();
                float len = this.getBeamLength();
                for (int i = 0; i < 5; i++) {
                    double d = this.random.nextDouble() * len;
                    Vec3 p = origin.add(dir.scale(d));
                    this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 0.0, 0.02, 0.0);
                }
            }
            return;
        }

        LivingEntity owner = this.resolveOwner();
        if (owner != null && !owner.isAlive()) {
            this.discard();
            return;
        }

        if (this.tickCount > TOTAL_LIFE) {
            this.discard();
            return;
        }

        LivingEntity target = this.resolveTarget();
        if (this.tickCount < TELEGRAPH_TICKS) {
            this.entityData.set(DATA_STATE, STATE_TELEGRAPH);
            // Track smoothly for the first 1.6s, then lock the sight-line for the final 0.4s before irradiation
            if (target != null && this.tickCount <= TELEGRAPH_TICKS - 8) {
                this.steerAimTowards(target, 7.5F);
            }
            this.updateClippedBeamLength();
            if (this.level() instanceof ServerLevel server && this.tickCount % 3 == 0) {
                Vec3 origin = this.getBeamOrigin();
                Vec3 dir = this.getAimDirection();
                float len = this.getBeamLength();
                for (double d = 1.5; d < len; d += 2.5) {
                    Vec3 p = origin.add(dir.scale(d));
                    server.sendParticles(TORII_RED, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
                }
            }
        } else if (this.tickCount < TELEGRAPH_TICKS + LASER_TICKS) {
            if (this.tickCount == TELEGRAPH_TICKS) {
                this.entityData.set(DATA_STATE, STATE_FIRING);
                this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.SHUKO_TORII_LASER.get(), SoundSource.HOSTILE, 2.5F, 1.0F);
            }
            if (target != null) {
                this.steerAimTowards(target, 0.9F);
            }
            float beamLen = this.updateClippedBeamLength();
            this.damageAlongLaser(owner, beamLen);
            if (this.level() instanceof ServerLevel server && this.tickCount % 4 == 0) {
                Vec3 end = this.getBeamOrigin().add(this.getAimDirection().scale(beamLen));
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, end.x, end.y, end.z, 6, 0.25, 0.25, 0.25, 0.05);
                server.sendParticles(LASER_CYAN, end.x, end.y, end.z, 4, 0.2, 0.2, 0.2, 0.02);
            }
        } else {
            this.entityData.set(DATA_STATE, STATE_FADING);
        }
    }

    private float updateClippedBeamLength() {
        Vec3 origin = this.getBeamOrigin();
        Vec3 maxEnd = origin.add(this.getAimDirection().scale(MAX_RANGE));
        BlockHitResult hit = this.level().clip(new ClipContext(origin, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        float len = hit.getType() == HitResult.Type.MISS ? MAX_RANGE : (float) origin.distanceTo(hit.getLocation());
        this.entityData.set(DATA_BEAM_LEN, Math.max(1.0F, len));
        return len;
    }

    private void damageAlongLaser(@Nullable LivingEntity owner, float beamLen) {
        Vec3 start = this.getBeamOrigin();
        Vec3 dir = this.getAimDirection();
        Vec3 end = start.add(dir.scale(beamLen));
        AABB sweepBox = new AABB(start, end).inflate(BEAM_HIT_RADIUS + 1.0);

        List<LivingEntity> candidates = this.level().getEntitiesOfClass(LivingEntity.class, sweepBox, e ->
                e.isAlive() && !e.isSpectator() && !ShukoEntity.isShukoAlly(e));

        long now = this.level().getGameTime();
        for (LivingEntity victim : candidates) {
            Vec3 center = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
            double dist = distancePointToSegment(center, start, end);
            double threshold = BEAM_HIT_RADIUS + Math.max(victim.getBbWidth(), victim.getBbHeight() * 0.5) * 0.5;
            if (dist <= threshold) {
                long lastHit = victim.getPersistentData().getLong(TAG_LAST_LASER_HIT);
                if (now - lastHit >= HIT_INTERVAL_TICKS || now < lastHit) {
                    victim.getPersistentData().putLong(TAG_LAST_LASER_HIT, now);
                    victim.invulnerableTime = 0;
                    DamageSource source = ModDamageTypes.source(this.level(), ModDamageTypes.SHUKO_SPIRIT, this, owner);
                    victim.hurt(source, DAMAGE);
                    if (victim.isAlive()) {
                        victim.addEffect(new MobEffectInstance(ModEffects.SEVERE_BURN.get(), ShukoEntity.SEVERE_BURN_TICKS, 0), owner);
                        victim.addEffect(new MobEffectInstance(ModEffects.SHUKO_CURSE.get(), ShukoEntity.CURSE_TICKS, this.curseAmplifier), owner);
                    }
                    if (this.level() instanceof ServerLevel server) {
                        server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y, center.z, 12, 0.3, 0.4, 0.3, 0.06);
                    }
                }
            }
        }
    }

    private static double distancePointToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSqr = ab.lengthSqr();
        if (lenSqr < 1.0E-6) {
            return p.distanceTo(a);
        }
        double t = Mth.clamp(p.subtract(a).dot(ab) / lenSqr, 0.0, 1.0);
        return p.distanceTo(a.add(ab.scale(t)));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSqr) {
        return distSqr < 128.0 * 128.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }
        if (tag.hasUUID("Target")) {
            this.targetId = tag.getUUID("Target");
        }
        this.curseAmplifier = tag.getInt("CurseAmp");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
        if (this.targetId != null) {
            tag.putUUID("Target", this.targetId);
        }
        tag.putInt("CurseAmp", this.curseAmplifier);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
