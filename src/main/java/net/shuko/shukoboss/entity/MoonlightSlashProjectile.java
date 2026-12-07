package net.shuko.shukoboss.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 妖酒・月華斬り (Bewitched Sake: Moonlight Slash) - ground-hugging crescent slash wave fired 3 times in a row.
 * Deals 18 damage + Poison V (30s) + current phase's Shuko's Curse (60s). Never breaks or alters blocks.
 */
public class MoonlightSlashProjectile extends Projectile {
    public static final float DAMAGE = 18.0F;
    public static final double SPEED = 1.05;
    public static final double HALF_WIDTH = 1.45;
    public static final int MAX_LIFE = 28;

    private static final DustParticleOptions SAKE_VIOLET =
            new DustParticleOptions(new Vector3f(0.76F, 0.30F, 0.98F), 1.25F);
    private static final DustParticleOptions MOON_GOLD =
            new DustParticleOptions(new Vector3f(1.0F, 0.88F, 0.38F), 1.15F);

    private static final EntityDataAccessor<Integer> DATA_CURSE_AMP =
            SynchedEntityData.defineId(MoonlightSlashProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TILT =
            SynchedEntityData.defineId(MoonlightSlashProjectile.class, EntityDataSerializers.FLOAT);

    private final Set<UUID> hitEntities = new HashSet<>();

    public MoonlightSlashProjectile(EntityType<? extends MoonlightSlashProjectile> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public MoonlightSlashProjectile(Level level, LivingEntity owner, int curseAmplifier, float tiltDeg) {
        this(ModEntities.MOONLIGHT_SLASH.get(), level);
        this.setOwner(owner);
        this.setCurseAmplifier(curseAmplifier);
        this.setTilt(tiltDeg);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_CURSE_AMP, 0);
        this.entityData.define(DATA_TILT, 0.0F);
    }

    public int getCurseAmplifier() {
        return this.entityData.get(DATA_CURSE_AMP);
    }

    public void setCurseAmplifier(int amp) {
        this.entityData.set(DATA_CURSE_AMP, Mth.clamp(amp, 0, 4));
    }

    public float getTilt() {
        return this.entityData.get(DATA_TILT);
    }

    public void setTilt(float tiltDeg) {
        this.entityData.set(DATA_TILT, tiltDeg);
    }

    public void launchHorizontal(Vec3 dir) {
        Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
        if (horiz.lengthSqr() < 1.0E-5) {
            horiz = new Vec3(0.0, 0.0, 1.0);
        } else {
            horiz = horiz.normalize();
        }
        this.setDeltaMovement(horiz.scale(SPEED));
        float yaw = (float) (Mth.atan2(horiz.x, horiz.z) * Mth.RAD_TO_DEG);
        this.setYRot(yaw);
        this.yRotO = yaw;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && this.tickCount > MAX_LIFE) {
            this.discard();
            return;
        }

        Vec3 motion = this.getDeltaMovement();
        Vec3 horiz = new Vec3(motion.x, 0.0, motion.z);
        if (horiz.lengthSqr() > 1.0E-5) {
            float yaw = (float) (Mth.atan2(horiz.x, horiz.z) * Mth.RAD_TO_DEG);
            this.setYRot(yaw);
        }

        double nextX = this.getX() + motion.x;
        double nextZ = this.getZ() + motion.z;
        double nextY = this.getY();

        // Ground-hugging step check: climb up to 1.2 blocks or drop up to 2.0 blocks to hug terrain
        Double groundY = this.findGroundSurface(nextX, this.getY(), nextZ);
        if (groundY == null) {
            // Solid wall blocking forward movement -> dissipate cleanly without block damage
            if (!this.level().isClientSide) {
                if (this.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.4, this.getZ(),
                            14, 0.6, 0.3, 0.6, 0.05);
                    server.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 0.4, this.getZ(),
                            10, 0.6, 0.3, 0.6, 0.05);
                }
                this.discard();
            }
            return;
        }
        nextY = Mth.lerp(0.6, this.getY(), groundY + 0.15);
        this.setPos(nextX, nextY, nextZ);

        if (!this.level().isClientSide) {
            this.checkCrescentHits(horiz);
            if (this.level() instanceof ServerLevel server && this.tickCount % 2 == 0) {
                server.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX(), this.getY() + 0.55, this.getZ(),
                        1, 0.2, 0.1, 0.2, 0.0);
            }
        } else {
            Vec3 fwd = horiz.lengthSqr() > 1.0E-5 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
            Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
            for (int i = -2; i <= 2; i++) {
                double frac = i * 0.5;
                double px = this.getX() + right.x * (frac * HALF_WIDTH * 0.65) - fwd.x * (Math.abs(frac) * 0.35);
                double pz = this.getZ() + right.z * (frac * HALF_WIDTH * 0.65) - fwd.z * (Math.abs(frac) * 0.35);
                double py = this.getY() + 0.35 + (this.random.nextDouble() - 0.5) * 0.2;
                this.level().addParticle(i % 2 == 0 ? MOON_GOLD : SAKE_VIOLET, px, py, pz, 0.0, 0.02, 0.0);
            }
            this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.35, this.getZ(), 0.0, 0.02, 0.0);
        }
    }

    private Double findGroundSurface(double x, double currentY, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseBlockY = Mth.floor(currentY);
        // Check if blocked by a solid 2-block-tall wall directly ahead
        pos.set(x, baseBlockY + 1, z);
        boolean upperBlocked = !this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
        pos.set(x, baseBlockY, z);
        boolean lowerBlocked = !this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
        if (lowerBlocked && upperBlocked) {
            return null;
        }

        for (int dy = 1; dy >= -2; dy--) {
            int checkY = baseBlockY + dy;
            pos.set(x, checkY, z);
            BlockState state = this.level().getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(this.level(), pos);
            if (!shape.isEmpty()) {
                double top = checkY + shape.max(net.minecraft.core.Direction.Axis.Y);
                pos.set(x, Mth.floor(top + 0.1) + 1, z);
                if (this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty()) {
                    return top;
                }
            }
        }
        return currentY;
    }

    private void checkCrescentHits(Vec3 horiz) {
        Vec3 fwd = horiz.lengthSqr() > 1.0E-5 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
        Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
        AABB search = this.getBoundingBox().inflate(HALF_WIDTH + 0.8, 1.2, HALF_WIDTH + 0.8);
        Entity owner = this.getOwner();

        List<LivingEntity> candidates = this.level().getEntitiesOfClass(LivingEntity.class, search,
                e -> e.isAlive() && !e.isSpectator() && e != owner && !ShukoEntity.isShukoAlly(e));

        for (LivingEntity victim : candidates) {
            if (this.hitEntities.contains(victim.getUUID())) {
                continue;
            }
            Vec3 rel = victim.position().subtract(this.position());
            double along = rel.x * fwd.x + rel.z * fwd.z;
            double lateral = rel.x * right.x + rel.z * right.z;
            double halfBody = victim.getBbWidth() * 0.5;
            if (Math.abs(along) <= 1.15 + halfBody && Math.abs(lateral) <= HALF_WIDTH + halfBody
                    && victim.getY() + victim.getBbHeight() >= this.getY() - 0.3
                    && victim.getY() <= this.getY() + 1.6) {
                this.hitEntities.add(victim.getUUID());
                DamageSource source = owner instanceof LivingEntity livingOwner
                        ? this.damageSources().mobProjectile(this, livingOwner)
                        : this.damageSources().magic();
                boolean hurt = victim.hurt(source, DAMAGE);
                if (hurt || (!victim.isInvulnerableTo(source) && !victim.isDamageSourceBlocked(source))) {
                    victim.addEffect(new MobEffectInstance(MobEffects.POISON, ShukoEntity.POISON_TICKS, ShukoEntity.POISON_AMPLIFIER), owner);
                    victim.addEffect(new MobEffectInstance(ModEffects.SHUKO_CURSE.get(), ShukoEntity.CURSE_TICKS, this.getCurseAmplifier()), owner);
                    if (this.level() instanceof ServerLevel server) {
                        server.sendParticles(SAKE_VIOLET, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                14, 0.35, 0.4, 0.35, 0.02);
                        server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(),
                                10, 0.3, 0.4, 0.3, 0.04);
                    }
                }
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("CurseAmp", this.getCurseAmplifier());
        tag.putFloat("Tilt", this.getTilt());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.setCurseAmplifier(tag.getInt("CurseAmp"));
        this.setTilt(tag.getFloat("Tilt"));
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isOnFire() {
        return false;
    }
}
