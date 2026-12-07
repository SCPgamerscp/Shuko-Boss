package net.shuko.shukoboss.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModSounds;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.UUID;

/**
 * 妖狐の影分身 (Shadow Fox Clone) - semi-transparent illusion of Shuko with 40 HP and foxfire aura.
 * Fires the same homing bow barrage as the real Shuko if left alive.
 */
public class ShukoCloneEntity extends Monster implements GeoEntity {
    public static final float MAX_HEALTH = 40.0F;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    @Nullable
    private UUID ownerId;
    @Nullable
    private ShukoEntity cachedOwner;
    private int curseAmplifier = 1;

    private int bowCooldown = 35;
    private int bowActionTicks;
    private boolean drawingBow;
    private int strafeTicks;
    private boolean strafeRight;

    private RawAnimation idleAnim;
    private RawAnimation walkAnim;
    private RawAnimation runAnim;
    private RawAnimation deathAnim;
    private RawAnimation parallelAnim;

    public ShukoCloneEntity(EntityType<? extends ShukoCloneEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setMaxUpStep(1.0F);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        this.strafeRight = this.random.nextBoolean();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return 1.62F;
    }

    public void setOwner(ShukoEntity owner) {
        this.cachedOwner = owner;
        this.ownerId = owner.getUUID();
        this.curseAmplifier = owner.getCurseAmplifier();
    }

    @Nullable
    public UUID getOwnerId() {
        return this.ownerId;
    }

    @Nullable
    public ShukoEntity resolveOwner() {
        if (this.cachedOwner != null && !this.cachedOwner.isRemoved()) {
            return this.cachedOwner;
        }
        if (this.ownerId != null && this.level() instanceof ServerLevel server) {
            Entity e = server.getEntity(this.ownerId);
            if (e instanceof ShukoEntity shuko) {
                this.cachedOwner = shuko;
                return shuko;
            }
        }
        return null;
    }

    public int getCurseAmplifier() {
        ShukoEntity owner = this.resolveOwner();
        if (owner != null) {
            this.curseAmplifier = owner.getCurseAmplifier();
        }
        return this.curseAmplifier;
    }

    public void applyCloneDebuffs(LivingEntity victim) {
        victim.addEffect(new MobEffectInstance(MobEffects.POISON, ShukoEntity.POISON_TICKS, ShukoEntity.POISON_AMPLIFIER), this);
        victim.addEffect(new MobEffectInstance(ModEffects.SHUKO_CURSE.get(), ShukoEntity.CURSE_TICKS, this.getCurseAmplifier()), this);
        victim.setSecondsOnFire(ShukoEntity.FIRE_SECONDS);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new CloneBowGoal(this));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, ShukoEntity.class, ShukoCloneEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide && this.isAlive()) {
            this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    this.getRandomX(0.55), this.getY() + this.random.nextDouble() * 1.7, this.getRandomZ(0.55),
                    0.0, 0.03, 0.0);
            if (this.random.nextInt(2) == 0) {
                this.level().addParticle(ParticleTypes.WITCH,
                        this.getRandomX(0.6), this.getY() + this.random.nextDouble() * 1.6, this.getRandomZ(0.6),
                        0.0, 0.01, 0.0);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.bowCooldown > 0) {
            this.bowCooldown--;
        }
        ShukoEntity owner = this.resolveOwner();
        if (owner != null) {
            if (!owner.isAlive()) {
                this.poofAndDiscard();
                return;
            }
            if (this.getTarget() == null && owner.getTarget() != null && owner.getTarget().isAlive()) {
                this.setTarget(owner.getTarget());
            }
        }
    }

    void combatTick(LivingEntity target) {
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (!this.getMainHandItem().is(Items.BOW)) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        }

        double dist = this.distanceTo(target);
        boolean canSee = this.getSensing().hasLineOfSight(target);

        if (this.drawingBow) {
            this.bowActionTicks++;
            this.getNavigation().stop();
            this.lookAt(target, 30.0F, 30.0F);
            if (this.bowActionTicks == 18) {
                this.stopUsingItem();
                this.fireHomingBarrage(target);
            }
            if (this.bowActionTicks >= 26) {
                this.drawingBow = false;
                this.bowActionTicks = 0;
                this.bowCooldown = 55 + this.random.nextInt(15);
            }
            return;
        }

        if (dist > 20.0 || !canSee) {
            this.getNavigation().moveTo(target, 1.05);
        } else {
            this.getNavigation().stop();
            if (++this.strafeTicks >= 36) {
                this.strafeTicks = 0;
                this.strafeRight = !this.strafeRight;
            }
            this.getMoveControl().strafe(dist < 9.5 ? -0.45F : 0.15F, this.strafeRight ? 0.5F : -0.5F);
            this.lookAt(target, 30.0F, 30.0F);
        }

        if (canSee && this.bowCooldown <= 0) {
            this.drawingBow = true;
            this.bowActionTicks = 0;
            this.triggerAnim("action", ShukoAnimations.BOW);
            this.startUsingItem(InteractionHand.MAIN_HAND);
            this.playSound(ModSounds.SHUKO_BOW_DRAW.get(), 1.2F, 1.1F);
        }
    }

    private void fireHomingBarrage(LivingEntity target) {
        ShukoEntity owner = this.resolveOwner();
        int phase = owner != null ? owner.getPhase() : 2;
        int count = switch (phase) {
            case 1 -> 5;
            case 2 -> 5;
            default -> 7;
        };
        float spread = 65.0F;
        Vec3 aim = target.getEyePosition().subtract(this.getEyePosition()).normalize();
        for (int i = 0; i < count; i++) {
            float offset = -spread / 2.0F + spread * i / (count - 1);
            Vec3 dir = aim.yRot(offset * Mth.DEG_TO_RAD).add(0.0, 0.12, 0.0);
            ShukoArrow arrow = new ShukoArrow(this.level(), this);
            arrow.setHomingTarget(target);
            arrow.shoot(dir.x, dir.y, dir.z, 1.35F, 0.0F);
            this.level().addFreshEntity(arrow);
        }
        this.playSound(ModSounds.SHUKO_BOW_SHOOT.get(), 1.6F, 1.1F);
    }

    public void poofAndDiscard() {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.9, this.getZ(),
                    28, 0.4, 0.7, 0.4, 0.06);
            server.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.9, this.getZ(),
                    14, 0.35, 0.6, 0.35, 0.03);
        }
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.FOXFIRE_IMPACT.get(), SoundSource.HOSTILE, 1.0F, 1.2F);
        this.discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (ShukoEntity.isShukoAlly(source.getEntity()) || ShukoEntity.isShukoAlly(source.getDirectEntity())) {
            return false;
        }
        if (source.is(DamageTypes.IN_WALL)) {
            LivingEntity anchor = this.getTarget() != null ? this.getTarget() : this.resolveOwner();
            if (anchor != null) {
                this.randomTeleport(anchor.getX() + (this.random.nextDouble() - 0.5) * 8.0,
                        anchor.getY() + 2.0,
                        anchor.getZ() + (this.random.nextDouble() - 0.5) * 8.0, true);
            }
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        if (this.deathTime >= 8 && !this.level().isClientSide && !this.isRemoved()) {
            this.poofAndDiscard();
        }
    }

    @Override
    protected void dropFromLootTable(DamageSource source, boolean playerKill) {
        // Illusion clones drop nothing
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        // Illusion clones drop nothing
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SHUKO_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.FOXFIRE_IMPACT.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.ownerId != null) {
            tag.putUUID("Owner", this.ownerId);
        }
        tag.putInt("CurseAmp", this.curseAmplifier);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) {
            this.ownerId = tag.getUUID("Owner");
        }
        this.curseAmplifier = tag.getInt("CurseAmp");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        this.idleAnim = RawAnimation.begin().thenLoop(ShukoAnimations.name(ShukoAnimations.IDLE));
        this.walkAnim = RawAnimation.begin().thenLoop(ShukoAnimations.name(ShukoAnimations.WALK));
        this.runAnim = RawAnimation.begin().thenLoop(ShukoAnimations.name(ShukoAnimations.RUN));
        this.deathAnim = RawAnimation.begin().thenPlayAndHold(ShukoAnimations.name(ShukoAnimations.DEATH));
        this.parallelAnim = RawAnimation.begin().thenLoop(ShukoAnimations.name(ShukoAnimations.PARALLEL));

        controllers.add(new AnimationController<>(this, "movement", 5, this::movementPredicate));
        controllers.add(new AnimationController<>(this, "parallel", 5,
                state -> this.isDeadOrDying() ? PlayState.STOP : state.setAndContinue(this.parallelAnim)));

        AnimationController<ShukoCloneEntity> actionController = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String key : ShukoAnimations.ACTIONS) {
            actionController.triggerableAnim(key, RawAnimation.begin().thenPlay(ShukoAnimations.name(key)));
        }
        controllers.add(actionController);
    }

    private PlayState movementPredicate(AnimationState<ShukoCloneEntity> state) {
        if (this.isDeadOrDying()) {
            return state.setAndContinue(this.deathAnim);
        }
        if (state.isMoving()) {
            return state.setAndContinue(this.isAggressive() ? this.runAnim : this.walkAnim);
        }
        return state.setAndContinue(this.idleAnim);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    static class CloneBowGoal extends Goal {
        private final ShukoCloneEntity clone;

        CloneBowGoal(ShukoCloneEntity clone) {
            this.clone = clone;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.clone.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public void start() {
            this.clone.setAggressive(true);
        }

        @Override
        public void stop() {
            this.clone.setAggressive(false);
            this.clone.getNavigation().stop();
            if (this.clone.isUsingItem()) {
                this.clone.stopUsingItem();
            }
            this.clone.drawingBow = false;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = this.clone.getTarget();
            if (target != null) {
                this.clone.combatTick(target);
            }
        }
    }
}
