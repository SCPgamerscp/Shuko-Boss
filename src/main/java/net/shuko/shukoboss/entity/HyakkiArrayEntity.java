package net.shuko.shukoboss.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import net.shuko.shukoboss.effect.StunEffect;
import net.shuko.shukoboss.registry.ModDamageTypes;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * 神社の大宴会・百鬼狐火陣 (Grand Shrine Banquet: Hyakki Foxfire Array) - final-phase ultimate arena formation.
 * <p>
 * Expands a 15-block rotating foxfire barrage ring around floating Shuko while calling down visual-only
 * lightning strikes at players' feet (zero fire / zero block damage). Direct hits from either the rotating
 * foxfire ring or the lightning strikes inflict 20 damage + Severe Burn (20s) + Stun (3s).
 */
public class HyakkiArrayEntity extends Entity {
    public static final double OUTER_RADIUS = 15.0;
    public static final double MID_RADIUS = 8.5;
    public static final int OUTER_ORBS = 16;
    public static final int MID_ORBS = 8;
    public static final int DURATION_TICKS = 160;
    public static final float DAMAGE = 20.0F;
    public static final int STUN_TICKS = 3 * 20; // 3 seconds
    public static final int RING_HIT_COOLDOWN_TICKS = 15;
    public static final int LIGHTNING_TELEGRAPH_TICKS = 20;
    public static final double LIGHTNING_HIT_RADIUS = 2.2;

    private static final String TAG_LAST_ARRAY_HIT = "shuko_boss:last_hyakki_hit";

    @Nullable
    private UUID ownerId;
    @Nullable
    private LivingEntity cachedOwner;
    private final List<PendingLightning> pendingLightnings = new ArrayList<>();

    public HyakkiArrayEntity(EntityType<? extends HyakkiArrayEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public HyakkiArrayEntity(Level level, LivingEntity owner) {
        this(ModEntities.HYAKKI_ARRAY.get(), level);
        this.ownerId = owner.getUUID();
        this.cachedOwner = owner;
    }

    @Override
    protected void defineSynchedData() {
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

    /**
     * Computes local (dx, dy, dz) offsets of every orbiting foxfire orb at a given age in ticks.
     * Shared by server collision and client billboard rendering for exact visual-hitbox parity.
     */
    public static List<Vec3> computeOrbOffsets(float age) {
        float expand = Mth.clamp(age / 18.0F, 0.12F, 1.0F);
        List<Vec3> offsets = new ArrayList<>(OUTER_ORBS + MID_ORBS);

        double outerRadius = OUTER_RADIUS * expand;
        double outerSpin = age * 0.048;
        for (int i = 0; i < OUTER_ORBS; i++) {
            double angle = outerSpin + (Math.PI * 2.0 * i / OUTER_ORBS);
            double dy = 0.95 + 0.35 * Math.sin(age * 0.14 + i);
            offsets.add(new Vec3(Math.cos(angle) * outerRadius, dy, Math.sin(angle) * outerRadius));
        }

        double midRadius = MID_RADIUS * expand;
        double midSpin = -age * 0.062;
        for (int i = 0; i < MID_ORBS; i++) {
            double angle = midSpin + (Math.PI * 2.0 * i / MID_ORBS);
            double dy = 0.90 + 0.30 * Math.cos(age * 0.16 + i);
            offsets.add(new Vec3(Math.cos(angle) * midRadius, dy, Math.sin(angle) * midRadius));
        }
        return offsets;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            List<Vec3> offsets = computeOrbOffsets(this.tickCount);
            for (int i = 0; i < offsets.size(); i++) {
                if ((this.tickCount + i) % 2 == 0) {
                    Vec3 off = offsets.get(i);
                    this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            this.getX() + off.x, this.getY() + off.y, this.getZ() + off.z,
                            0.0, 0.02, 0.0);
                }
            }
            return;
        }

        LivingEntity owner = this.resolveOwner();
        if (this.tickCount > DURATION_TICKS || (owner != null && !owner.isAlive())) {
            this.discard();
            return;
        }

        if (this.tickCount >= 16) {
            this.checkRingHits(owner);
        }

        // Queue visual-only lightning strikes at nearby players' feet every 24 ticks
        if (this.tickCount >= 16 && this.tickCount <= DURATION_TICKS - 24 && (this.tickCount - 16) % 24 == 0) {
            this.queueLightningStrikes();
        }
        this.tickPendingLightnings(owner);
    }

    private void checkRingHits(@Nullable LivingEntity owner) {
        List<Vec3> orbs = computeOrbOffsets(this.tickCount);
        AABB arenaBox = new AABB(this.getX() - OUTER_RADIUS - 2.0, this.getY() - 3.0, this.getZ() - OUTER_RADIUS - 2.0,
                this.getX() + OUTER_RADIUS + 2.0, this.getY() + 5.0, this.getZ() + OUTER_RADIUS + 2.0);

        List<LivingEntity> candidates = this.level().getEntitiesOfClass(LivingEntity.class, arenaBox, e ->
                e.isAlive() && !e.isSpectator() && !ShukoEntity.isShukoAlly(e));

        long now = this.level().getGameTime();
        Vec3 base = this.position();
        for (LivingEntity victim : candidates) {
            long last = victim.getPersistentData().getLong(TAG_LAST_ARRAY_HIT);
            if (now - last < RING_HIT_COOLDOWN_TICKS && now >= last) {
                continue;
            }
            AABB hitBox = victim.getBoundingBox().inflate(0.75, 0.65, 0.75);
            for (Vec3 off : orbs) {
                Vec3 orbWorld = base.add(off);
                if (hitBox.contains(orbWorld)) {
                    victim.getPersistentData().putLong(TAG_LAST_ARRAY_HIT, now);
                    this.applyArrayStrike(victim, owner);
                    break;
                }
            }
        }
    }

    private void queueLightningStrikes() {
        AABB search = new AABB(this.getX() - 24.0, this.getY() - 10.0, this.getZ() - 24.0,
                this.getX() + 24.0, this.getY() + 16.0, this.getZ() + 24.0);
        List<LivingEntity> targets = new ArrayList<>();
        for (Player p : this.level().getEntitiesOfClass(Player.class, search,
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative())) {
            targets.add(p);
        }
        for (Mob mob : this.level().getEntitiesOfClass(Mob.class, search,
                m -> m.isAlive() && !ShukoEntity.isShukoAlly(m) && m.getTarget() != null && ShukoEntity.isShukoAlly(m.getTarget()))) {
            targets.add(mob);
        }
        if (targets.isEmpty() && this.resolveOwner() instanceof Mob ownerMob && ownerMob.getTarget() != null
                && ownerMob.getTarget().isAlive() && !ownerMob.getTarget().isSpectator()) {
            targets.add(ownerMob.getTarget());
        }
        for (LivingEntity target : targets) {
            double y = snapToGround(this.level(), target.getX(), target.getY(), target.getZ());
            this.pendingLightnings.add(new PendingLightning(new Vec3(target.getX(), y, target.getZ()), LIGHTNING_TELEGRAPH_TICKS));
        }
    }

    private void tickPendingLightnings(@Nullable LivingEntity owner) {
        if (!(this.level() instanceof ServerLevel server) || this.pendingLightnings.isEmpty()) {
            return;
        }
        Iterator<PendingLightning> it = this.pendingLightnings.iterator();
        while (it.hasNext()) {
            PendingLightning pending = it.next();
            pending.ticksLeft--;
            if (pending.ticksLeft > 0) {
                if (pending.ticksLeft % 2 == 0) {
                    int pts = 12;
                    for (int i = 0; i < pts; i++) {
                        double a = (Math.PI * 2.0 * i / pts) + pending.ticksLeft * 0.2;
                        double rx = pending.pos.x + Math.cos(a) * LIGHTNING_HIT_RADIUS;
                        double rz = pending.pos.z + Math.sin(a) * LIGHTNING_HIT_RADIUS;
                        server.sendParticles(i % 2 == 0 ? StunEffect.BIND_YELLOW : StunEffect.BIND_PURPLE,
                                rx, pending.pos.y + 0.1, rz, 1, 0.02, 0.02, 0.02, 0.0);
                    }
                    server.sendParticles(ParticleTypes.ELECTRIC_SPARK, pending.pos.x, pending.pos.y + 0.2, pending.pos.z,
                            4, 0.6, 0.2, 0.6, 0.05);
                }
            } else {
                // Visual-only lightning bolt: never starts fires, never damages blocks or items
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(server);
                if (bolt != null) {
                    bolt.moveTo(pending.pos.x, pending.pos.y, pending.pos.z);
                    bolt.setVisualOnly(true);
                    server.addFreshEntity(bolt);
                }
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pending.pos.x, pending.pos.y + 0.6, pending.pos.z,
                        25, 0.9, 1.0, 0.9, 0.08);
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, pending.pos.x, pending.pos.y + 1.0, pending.pos.z,
                        20, 0.8, 1.0, 0.8, 0.15);

                AABB strikeBox = new AABB(
                        pending.pos.x - LIGHTNING_HIT_RADIUS, pending.pos.y - 1.0, pending.pos.z - LIGHTNING_HIT_RADIUS,
                        pending.pos.x + LIGHTNING_HIT_RADIUS, pending.pos.y + 3.5, pending.pos.z + LIGHTNING_HIT_RADIUS);
                double rSqr = LIGHTNING_HIT_RADIUS * LIGHTNING_HIT_RADIUS;
                for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, strikeBox, e ->
                        e.isAlive() && !e.isSpectator() && !ShukoEntity.isShukoAlly(e))) {
                    double dx = victim.getX() - pending.pos.x;
                    double dz = victim.getZ() - pending.pos.z;
                    if (dx * dx + dz * dz <= rSqr) {
                        this.applyArrayStrike(victim, owner);
                    }
                }
                it.remove();
            }
        }
    }

    private void applyArrayStrike(LivingEntity victim, @Nullable LivingEntity owner) {
        DamageSource source = ModDamageTypes.source(this.level(), ModDamageTypes.SHUKO_SPIRIT, this, owner);
        victim.hurt(source, DAMAGE);
        if (victim.isAlive()) {
            victim.addEffect(new MobEffectInstance(ModEffects.SEVERE_BURN.get(), ShukoEntity.SEVERE_BURN_TICKS, 0), owner);
            StunEffect.applyToTarget(victim, STUN_TICKS, owner != null ? owner : this);
        }
    }

    public static double snapToGround(Level level, double x, double startY, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseY = Mth.floor(startY);
        for (int dy = 1; dy >= -10; dy--) {
            int cy = baseY + dy;
            pos.set(x, cy, z);
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                return cy + shape.max(Direction.Axis.Y);
            }
        }
        return startY;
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
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    private static final class PendingLightning {
        final Vec3 pos;
        int ticksLeft;

        PendingLightning(Vec3 pos, int ticksLeft) {
            this.pos = pos;
            this.ticksLeft = ticksLeft;
        }
    }
}
