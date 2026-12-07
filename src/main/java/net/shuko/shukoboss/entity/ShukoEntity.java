package net.shuko.shukoboss.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.shuko.shukoboss.registry.ModDamageTypes;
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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * 神社と狐の守人　酒狐 (Shuko, Guardian of the Shrine and Foxes).
 * <p>
 * Phases (monotonic, never revert even if regeneration heals her back up):
 * <ul>
 *     <li>Phase 1 (HP 1000-501): curse Lv1, Regeneration III</li>
 *     <li>Phase 2 (HP 500-101): curse Lv2, Regeneration III, unlocks 狐火の雨 (foxfire rain)</li>
 *     <li>Phase 3 (HP 100 or less): curse Lv3, Regeneration IV</li>
 * </ul>
 * AI: melee with a netherite sword within 8 blocks, homing arrow barrage beyond 8 blocks, back steps,
 * teleports, the 100-block global attack every 30 seconds, and the foxfire rain from phase 2.
 * The boss never breaks or ignites blocks.
 */
public class ShukoEntity extends Monster implements GeoEntity {
    // ---- tuning constants -------------------------------------------------------------------------------------
    public static final float MAX_HEALTH = 1000.0F;
    public static final float MELEE_DAMAGE = 15.0F;
    public static final float ARROW_DAMAGE = 12.0F;
    public static final float GLOBAL_DAMAGE = 30.0F;
    public static final double MELEE_SWITCH_DISTANCE = 8.0;
    public static final double GLOBAL_RANGE = 100.0;
    public static final double RAIN_RADIUS = 12.0;
    public static final int RAIN_DURATION_TICKS = 15 * 20;
    public static final int GLOBAL_COOLDOWN_TICKS = 30 * 20;
    public static final int POISON_TICKS = 30 * 20;
    public static final int POISON_AMPLIFIER = 4; // Poison V
    public static final int CURSE_TICKS = 60 * 20;
    public static final int SEVERE_BURN_TICKS = 20 * 20;
    public static final int FIRE_SECONDS = 10;
    public static final int XP_REWARD = 100000;
    public static final int PHASE_2_HEALTH = 500;
    public static final int PHASE_3_HEALTH = 100;

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(ShukoEntity.class, EntityDataSerializers.INT);

    private final ServerBossEvent bossEvent;
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    // ---- combat state -------------------------------------------------------------------------------------------
    private Action action = Action.NONE;
    private int actionTicks;
    private int meleeCooldown;
    private int bowCooldown = 20;
    private int globalCooldown = 200;
    private int rainCooldown;
    private int rainTicks;
    private int teleportCooldown = 60;
    private int backstepCooldown = 60;
    private int stuckTicks;
    private int strafeTicks;
    private boolean strafeRight;

    // client-side animation instances (built lazily so YSM remapping is honoured)
    private RawAnimation idleAnim;
    private RawAnimation walkAnim;
    private RawAnimation runAnim;
    private RawAnimation deathAnim;
    private RawAnimation parallelAnim;

    public ShukoEntity(EntityType<? extends ShukoEntity> type, Level level) {
        super(type, level);
        this.xpReward = XP_REWARD;
        this.bossEvent = new ServerBossEvent(Component.translatable("entity.shuko_boss.shuko"),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        this.bossEvent.setDarkenScreen(false);
        this.bossEvent.setPlayBossMusic(false); // custom BGM is handled client side
        this.setPersistenceRequired();
        this.setMaxUpStep(1.0F);
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.ARMOR, 20.0)            // = full diamond armor
                .add(Attributes.ARMOR_TOUGHNESS, 8.0)   // = full diamond armor
                .add(Attributes.MOVEMENT_SPEED, 0.34)   // faster than a player
                .add(Attributes.ATTACK_DAMAGE, MELEE_DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK, 1.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.0) // takes normal knockback
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return 1.62F;
    }

    // =============================================================================================================
    // Setup
    // =============================================================================================================
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_PHASE, 1);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new ShukoCombatGoal(this));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, ShukoEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data, tag);
        this.equip(Items.NETHERITE_SWORD);
        this.setHealth(this.getMaxHealth());
        this.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, this.regenAmplifier(), false, true));
        return result;
    }

    // =============================================================================================================
    // Phase helpers
    // =============================================================================================================
    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    private void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
    }

    /** Amplifier of 酒狐の呪い for the current phase (0 = Lv1). */
    public int getCurseAmplifier() {
        return Mth.clamp(this.getPhase() - 1, 0, 2);
    }

    private void updatePhase() {
        int phase = this.getPhase();
        float hp = this.getHealth();
        int target = phase;
        if (hp <= PHASE_3_HEALTH) {
            target = 3;
        } else if (hp <= PHASE_2_HEALTH) {
            target = Math.max(phase, 2);
        }
        if (target > phase) {
            this.setPhase(target);
            this.onPhaseChanged(target);
        }
    }

    private void onPhaseChanged(int phase) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        Component msg = Component.translatable("message.shuko_boss.phase" + phase)
                .withStyle(phase == 3 ? ChatFormatting.DARK_PURPLE : ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (ServerPlayer player : this.playersInRange(GLOBAL_RANGE)) {
            player.displayClientMessage(msg, false);
            player.playNotifySound(ModSounds.SHUKO_PHASE_CHANGE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        this.triggerAnim("action", ShukoAnimations.PHASE);
        broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 120, 1.5, 1.0, 1.5, 0.15);
        broadcastParticles(server, ParticleTypes.WITCH, this.getX(), this.getY() + 1.0, this.getZ(), 80, 1.5, 1.0, 1.5, 0.1);

        // shockwave: push nearby attackers away (no block damage)
        for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.0),
                e -> e != this && !(e instanceof ShukoEntity))) {
            Vec3 push = e.position().subtract(this.position()).normalize();
            e.knockback(1.5, -push.x, -push.z);
            e.hurtMarked = true;
        }
        this.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, this.regenAmplifier(), false, true));
        if (phase == 2) {
            this.rainCooldown = 0; // open phase 2 with the foxfire rain
        } else if (phase == 3) {
            this.globalCooldown = Math.min(this.globalCooldown, 100);
            this.rainCooldown = Math.min(this.rainCooldown, 60);
        }
    }

    private int regenAmplifier() {
        return this.getPhase() >= 3 ? 3 : 2; // Regeneration IV in the final phase, III otherwise
    }

    // =============================================================================================================
    // Ticking
    // =============================================================================================================
    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide && this.isAlive()) {
            int phase = this.getPhase();
            if (phase >= 2 && this.random.nextInt(3) == 0) {
                this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, this.getRandomX(0.6), this.getRandomY(), this.getRandomZ(0.6), 0.0, 0.02, 0.0);
            }
            if (phase >= 3) {
                this.level().addParticle(ParticleTypes.WITCH, this.getRandomX(0.8), this.getRandomY(), this.getRandomZ(0.8), 0.0, 0.0, 0.0);
                if (this.random.nextInt(4) == 0) {
                    this.level().addParticle(ParticleTypes.FLAME, this.getRandomX(0.6), this.getY() + 0.1, this.getRandomZ(0.6), 0.0, 0.03, 0.0);
                }
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        this.tickCooldowns();
        this.updatePhase();

        if (this.tickCount % 20 == 0) {
            // keep the phase regeneration buff permanently active
            this.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, this.regenAmplifier(), false, true));
            this.updateBossBarPlayers();
        }
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());

        this.tickFoxfireRain();

        LivingEntity target = this.getTarget();
        if (target != null && (this.isInWater() || this.isInLava()) && this.teleportCooldown <= 0) {
            this.teleportNear(target, false);
        }
        if (target == null && this.action != Action.NONE) {
            this.action = Action.NONE;
        }
    }

    private void tickCooldowns() {
        if (this.meleeCooldown > 0) this.meleeCooldown--;
        if (this.bowCooldown > 0) this.bowCooldown--;
        if (this.globalCooldown > 0) this.globalCooldown--;
        if (this.rainCooldown > 0) this.rainCooldown--;
        if (this.teleportCooldown > 0) this.teleportCooldown--;
        if (this.backstepCooldown > 0) this.backstepCooldown--;
    }

    // =============================================================================================================
    // Combat AI (driven by ShukoCombatGoal)
    // =============================================================================================================
    void combatTick(LivingEntity target) {
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double dist = this.distanceTo(target);
        boolean canSee = this.getSensing().hasLineOfSight(target);

        if (this.action != Action.NONE) {
            this.tickAction(target, dist);
            return;
        }

        // 1) global attack - highest priority whenever it is ready
        if (this.globalCooldown <= 0 && !this.playersInRange(GLOBAL_RANGE).isEmpty()) {
            this.startAction(Action.GLOBAL_CHARGE);
            return;
        }
        // 2) foxfire rain (phase 2+)
        if (this.getPhase() >= 2 && this.rainCooldown <= 0 && this.rainTicks <= 0 && dist <= 24.0) {
            this.startAction(Action.RAIN_CAST);
            return;
        }
        // 3) gap closing teleport
        if (this.teleportCooldown <= 0 && (dist > 28.0 || this.stuckTicks > 40 || (!canSee && this.random.nextInt(60) == 0))) {
            if (this.teleportNear(target, this.random.nextBoolean())) {
                return;
            }
        }

        if (dist <= MELEE_SWITCH_DISTANCE) {
            // ---- melee mode
            this.equip(Items.NETHERITE_SWORD);
            if (dist < 2.5 && this.backstepCooldown <= 0 && this.random.nextFloat() < 0.06F) {
                this.startAction(Action.BACKSTEP);
                return;
            }
            if (this.teleportCooldown <= 0 && this.random.nextFloat() < 0.008F && this.teleportNear(target, true)) {
                return; // vanish and reappear behind the target
            }
            this.getNavigation().moveTo(target, 1.2);
            if (this.getNavigation().isDone() && dist > 3.0) {
                this.stuckTicks++;
            } else {
                this.stuckTicks = 0;
            }
            if (this.meleeCooldown <= 0 && this.isInMeleeReach(target)) {
                this.startAction(Action.MELEE);
            }
        } else {
            // ---- ranged mode
            this.equip(Items.BOW);
            this.stuckTicks = 0;
            if (dist > 20.0 || !canSee) {
                this.getNavigation().moveTo(target, 1.1);
            } else {
                this.getNavigation().stop();
                if (++this.strafeTicks >= 40) {
                    this.strafeTicks = 0;
                    this.strafeRight = !this.strafeRight;
                }
                this.getMoveControl().strafe(dist < 12.0 ? -0.4F : 0.2F, this.strafeRight ? 0.5F : -0.5F);
                this.lookAt(target, 30.0F, 30.0F);
            }
            if (canSee && this.bowCooldown <= 0) {
                this.startAction(Action.BOW);
            }
        }
    }

    private boolean isInMeleeReach(LivingEntity target) {
        double reach = 3.0 + target.getBbWidth() * 0.5;
        return this.distanceToSqr(target) <= reach * reach;
    }

    private void startAction(Action next) {
        this.action = next;
        this.actionTicks = 0;
        if (next.anim != null) {
            this.triggerAnim("action", next.anim);
        }
        switch (next) {
            case BOW -> {
                this.equip(Items.BOW);
                this.startUsingItem(InteractionHand.MAIN_HAND);
                this.playSound(ModSounds.SHUKO_BOW_DRAW.get(), 1.5F, 1.0F);
            }
            case MELEE -> this.equip(Items.NETHERITE_SWORD);
            case RAIN_CAST -> this.playSound(ModSounds.SHUKO_FOXFIRE_RAIN.get(), 3.0F, 0.9F);
            case GLOBAL_CHARGE -> {
                Component warn = Component.translatable("message.shuko_boss.global_charge").withStyle(ChatFormatting.LIGHT_PURPLE);
                for (ServerPlayer player : this.playersInRange(GLOBAL_RANGE)) {
                    player.displayClientMessage(warn, true);
                    player.playNotifySound(ModSounds.SHUKO_GLOBAL_CHARGE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                }
            }
            default -> {
            }
        }
    }

    private void endAction() {
        if (this.isUsingItem()) {
            this.stopUsingItem();
        }
        this.action = Action.NONE;
        this.actionTicks = 0;
    }

    private void tickAction(LivingEntity target, double dist) {
        this.actionTicks++;
        boolean finalPhase = this.getPhase() >= 3;
        switch (this.action) {
            case MELEE -> {
                this.getNavigation().moveTo(target, 1.0);
                if (this.actionTicks == 6) {
                    this.playSound(ModSounds.SHUKO_MELEE.get(), 1.2F, 0.9F + this.random.nextFloat() * 0.2F);
                    if (this.isInMeleeReach(target)) {
                        this.doHurtTarget(target);
                    }
                }
                if (this.actionTicks >= this.action.duration) {
                    this.meleeCooldown = finalPhase ? 10 : 16;
                    this.endAction();
                }
            }
            case BOW -> {
                this.getNavigation().stop();
                this.lookAt(target, 30.0F, 30.0F);
                if (this.actionTicks == 18) {
                    this.stopUsingItem();
                    this.fireBarrage(target);
                }
                if (this.actionTicks >= this.action.duration) {
                    this.bowCooldown = finalPhase ? 30 : 45;
                    this.endAction();
                }
            }
            case RAIN_CAST -> {
                this.getNavigation().stop();
                if (this.level() instanceof ServerLevel server && this.actionTicks % 2 == 0) {
                    broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 2.2, this.getZ(), 6, 0.6, 0.2, 0.6, 0.05);
                }
                if (this.actionTicks == 20) {
                    this.rainTicks = RAIN_DURATION_TICKS;
                }
                if (this.actionTicks >= this.action.duration) {
                    this.rainCooldown = RAIN_DURATION_TICKS + (finalPhase ? 100 : 200);
                    this.endAction();
                }
            }
            case GLOBAL_CHARGE -> {
                this.getNavigation().stop();
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.0, 1.0, 0.0));
                if (this.level() instanceof ServerLevel server) {
                    this.spawnChargeParticles(server);
                }
                if (this.actionTicks >= this.action.duration) {
                    this.startAction(Action.GLOBAL_RELEASE);
                }
            }
            case GLOBAL_RELEASE -> {
                this.getNavigation().stop();
                if (this.actionTicks == 1) {
                    this.globalCooldown = GLOBAL_COOLDOWN_TICKS;
                    this.doGlobalAttack();
                }
                if (this.actionTicks >= this.action.duration) {
                    this.endAction();
                }
            }
            case BACKSTEP -> {
                if (this.actionTicks == 1) {
                    this.getNavigation().stop();
                    Vec3 away = this.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
                    away = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, this.getYRot() + 180.0F) : away.normalize();
                    this.setDeltaMovement(away.x * 1.4, 0.45, away.z * 1.4);
                    this.hasImpulse = true;
                    this.playSound(ModSounds.SHUKO_BACKSTEP.get(), 1.0F, 1.0F);
                    if (this.level() instanceof ServerLevel server) {
                        broadcastParticles(server, ParticleTypes.CLOUD, this.getX(), this.getY() + 0.1, this.getZ(), 10, 0.3, 0.05, 0.3, 0.02);
                    }
                }
                if (this.actionTicks >= this.action.duration) {
                    this.backstepCooldown = 80;
                    this.bowCooldown = Math.min(this.bowCooldown, 4); // follow up with a quick barrage
                    this.endAction();
                }
            }
            default -> this.endAction();
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        // fixed 15 damage regardless of the equipped sword's own attribute modifiers
        DamageSource source = this.damageSources().mobAttack(this);
        boolean hurt = target.hurt(source, MELEE_DAMAGE);
        if (target instanceof LivingEntity living && (hurt || (!living.isInvulnerableTo(source) && !living.isDamageSourceBlocked(source)))) {
            if (hurt) {
                float yaw = this.getYRot() * Mth.DEG_TO_RAD;
                living.knockback(1.2, Mth.sin(yaw), -Mth.cos(yaw));
            }
            this.applyShukoDebuffs(living);
            if (this.level() instanceof ServerLevel server) {
                broadcastParticles(server, ParticleTypes.FLAME, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
                        12, 0.35, 0.4, 0.35, 0.04);
            }
        }
        if (hurt) {
            this.setLastHurtMob(target);
            this.doEnchantDamageEffects(this, target);
        }
        return hurt;
    }

    /** Poison V (30s) + 酒狐の呪い of the current phase (60s) + 炎上 (10s). Applied by every one of Shuko's attacks. */
    public void applyShukoDebuffs(LivingEntity victim) {
        victim.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, POISON_AMPLIFIER), this);
        victim.addEffect(new MobEffectInstance(ModEffects.SHUKO_CURSE.get(), CURSE_TICKS, this.getCurseAmplifier()), this);
        victim.setSecondsOnFire(FIRE_SECONDS);
    }

    // ---- bow barrage --------------------------------------------------------------------------------------------
    private void fireBarrage(LivingEntity target) {
        int count = switch (this.getPhase()) {
            case 1 -> 5;
            case 2 -> 7;
            default -> 9;
        };
        float spread = 70.0F;
        Vec3 aim = target.getEyePosition().subtract(this.getEyePosition()).normalize();
        for (int i = 0; i < count; i++) {
            float offset = -spread / 2.0F + spread * i / (count - 1);
            Vec3 dir = aim.yRot(offset * Mth.DEG_TO_RAD).add(0.0, 0.12, 0.0);
            ShukoArrow arrow = new ShukoArrow(this.level(), this);
            arrow.setHomingTarget(target);
            arrow.shoot(dir.x, dir.y, dir.z, 1.4F, 0.0F);
            this.level().addFreshEntity(arrow);
        }
        this.playSound(ModSounds.SHUKO_BOW_SHOOT.get(), 2.0F, 1.0F);
    }

    // ---- foxfire rain -------------------------------------------------------------------------------------------
    private void tickFoxfireRain() {
        if (this.rainTicks <= 0) {
            return;
        }
        this.rainTicks--;
        int perTick = this.getPhase() >= 3 ? 3 : 2;
        for (int i = 0; i < perTick; i++) {
            double r = RAIN_RADIUS * Math.sqrt(this.random.nextDouble());
            double a = this.random.nextDouble() * Math.PI * 2.0;
            this.spawnFoxfire(this.getX() + Math.cos(a) * r, this.getZ() + Math.sin(a) * r);
        }
        if (this.rainTicks % 10 == 0) {
            // make sure everybody inside the circle is under fire
            for (Player player : this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(RAIN_RADIUS, 16.0, RAIN_RADIUS),
                    p -> !p.isSpectator() && horizontalDistSqr(p, this) <= RAIN_RADIUS * RAIN_RADIUS)) {
                this.spawnFoxfire(player.getX() + (this.random.nextDouble() - 0.5) * 2.0, player.getZ() + (this.random.nextDouble() - 0.5) * 2.0);
            }
        }
        if (this.rainTicks % 40 == 0) {
            this.playSound(ModSounds.SHUKO_FOXFIRE_RAIN.get(), 2.0F, 0.8F + this.random.nextFloat() * 0.3F);
        }
    }

    private static double horizontalDistSqr(Entity a, Entity b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    private void spawnFoxfire(double x, double z) {
        // find free air above the boss so the rain also works under roofs
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int free = 0;
        for (int dy = 1; dy <= 14; dy++) {
            pos.set(x, this.getY() + dy, z);
            if (!this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty()) {
                break;
            }
            free = dy;
        }
        double y = this.getY() + Math.max(free - 1, 2) + this.random.nextDouble();
        FoxfireProjectile foxfire = new FoxfireProjectile(this.level(), this);
        foxfire.setPos(x, y, z);
        foxfire.setDeltaMovement((this.random.nextDouble() - 0.5) * 0.1, -0.6 - this.random.nextDouble() * 0.3, (this.random.nextDouble() - 0.5) * 0.1);
        this.level().addFreshEntity(foxfire);
    }

    // ---- global attack ------------------------------------------------------------------------------------------
    private void spawnChargeParticles(ServerLevel server) {
        List<ServerPlayer> viewers = this.playersInRange(GLOBAL_RANGE + 28.0);
        for (int i = 0; i < 20; i++) {
            double r = 3.0 + this.random.nextDouble() * 8.0;
            double theta = this.random.nextDouble() * Math.PI * 2.0;
            double phi = (this.random.nextDouble() - 0.3) * Math.PI * 0.6;
            double dx = Math.cos(theta) * Math.cos(phi) * r;
            double dy = Math.sin(phi) * r;
            double dz = Math.sin(theta) * Math.cos(phi) * r;
            // ENCHANT particles fly from (pos + delta) towards pos: they converge on Shuko
            for (ServerPlayer viewer : viewers) {
                server.sendParticles(viewer, ParticleTypes.ENCHANT, true, this.getX(), this.getY() + 1.4, this.getZ(), 0, dx, dy, dz, 1.0);
            }
        }
        // a smaller converging swirl around each threatened player, so far away players also see the warning
        if (this.actionTicks % 2 == 0) {
            for (ServerPlayer player : this.playersInRange(GLOBAL_RANGE)) {
                for (int i = 0; i < 6; i++) {
                    double a = this.random.nextDouble() * Math.PI * 2.0;
                    double r = 1.5 + this.random.nextDouble() * 2.0;
                    server.sendParticles(player, ParticleTypes.ENCHANT, true, player.getX(), player.getY() + 1.0, player.getZ(), 0,
                            Math.cos(a) * r, this.random.nextDouble() * 1.5, Math.sin(a) * r, 1.0);
                }
            }
        }
    }

    private void doGlobalAttack() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        DamageSource source = ModDamageTypes.source(this.level(), ModDamageTypes.SHUKO_SPIRIT, this, this);
        List<LivingEntity> victims = new ArrayList<>(this.playersInRange(GLOBAL_RANGE));
        // also hit anything that is currently fighting Shuko (tamed wolves, golems ...)
        victims.addAll(this.level().getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(GLOBAL_RANGE),
                m -> m.getTarget() == this && m.distanceToSqr(this) <= GLOBAL_RANGE * GLOBAL_RANGE));
        for (LivingEntity victim : victims) {
            victim.hurt(source, GLOBAL_DAMAGE);
            if (victim.isAlive()) {
                this.applyShukoDebuffs(victim);
            }
            broadcastParticles(server, ParticleTypes.FLAME, victim.getX(), victim.getY() + 1.0, victim.getZ(), 25, 0.5, 1.0, 0.5, 0.05);
            broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, victim.getX(), victim.getY() + 1.0, victim.getZ(), 30, 0.5, 1.0, 0.5, 0.05);
            broadcastParticles(server, ParticleTypes.WITCH, victim.getX(), victim.getY() + 1.0, victim.getZ(), 20, 0.5, 1.0, 0.5, 0.1);
            if (victim instanceof ServerPlayer player) {
                player.playNotifySound(ModSounds.SHUKO_GLOBAL_RELEASE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
            }
        }
        // expanding ring at Shuko's feet (visual only - no blocks are touched)
        for (int i = 0; i < 72; i++) {
            double a = Math.PI * 2.0 * i / 72.0;
            broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.2, this.getZ(), 0,
                    Math.cos(a), 0.05, Math.sin(a), 0.8);
        }
        broadcastParticles(server, ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.0, this.getZ(), 1, 0, 0, 0, 0);
    }

    // ---- teleport -----------------------------------------------------------------------------------------------
    boolean teleportNear(LivingEntity target, boolean behind) {
        Vec3 from = this.position();
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle;
            double radius;
            if (behind && attempt < 8) {
                // look vector is (-sin yaw, cos yaw); behind is its opposite => angle = yaw - 90deg
                angle = (target.getYRot() - 90.0F) * Mth.DEG_TO_RAD + (this.random.nextDouble() - 0.5) * 1.2;
                radius = 2.0 + this.random.nextDouble() * 1.5;
            } else {
                angle = this.random.nextDouble() * Math.PI * 2.0;
                radius = 4.0 + this.random.nextDouble() * 6.0;
            }
            double x = target.getX() + Math.cos(angle) * radius;
            double z = target.getZ() + Math.sin(angle) * radius;
            double y = target.getY() + 3.0;
            if (this.randomTeleport(x, y, z, true)) {
                this.getNavigation().stop();
                this.level().playSound(null, from.x, from.y, from.z, ModSounds.SHUKO_TELEPORT.get(), SoundSource.HOSTILE, 1.5F, 1.0F);
                this.playSound(ModSounds.SHUKO_TELEPORT.get(), 1.5F, 1.2F);
                if (this.level() instanceof ServerLevel server) {
                    broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, from.x, from.y + 1.0, from.z, 30, 0.4, 0.8, 0.4, 0.05);
                    broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
                }
                this.triggerAnim("action", ShukoAnimations.TELEPORT);
                this.teleportCooldown = this.getPhase() >= 3 ? 80 : 140;
                this.stuckTicks = 0;
                this.lookAt(target, 360.0F, 360.0F);
                return true;
            }
        }
        this.teleportCooldown = 20;
        return false;
    }

    // ---- misc helpers -------------------------------------------------------------------------------------------
    private void equip(Item item) {
        if (!this.getMainHandItem().is(item)) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        }
    }

    public List<ServerPlayer> playersInRange(double range) {
        if (!(this.level() instanceof ServerLevel server)) {
            return List.of();
        }
        List<ServerPlayer> list = new ArrayList<>();
        for (ServerPlayer player : server.players()) {
            if (player.isAlive() && !player.isSpectator() && player.distanceToSqr(this) <= range * range) {
                list.add(player);
            }
        }
        return list;
    }

    private static void broadcastParticles(ServerLevel server, ParticleOptions type, double x, double y, double z, int count,
                                           double dx, double dy, double dz, double speed) {
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(x, y, z) <= 128.0 * 128.0) {
                server.sendParticles(player, type, true, x, y, z, count, dx, dy, dz, speed);
            }
        }
    }

    /** Called by the summoning item. */
    public void onSummoned(@Nullable Player summoner) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.SHUKO_SUMMON.get(), SoundSource.HOSTILE, 4.0F, 1.0F);
        broadcastParticles(server, ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 80, 0.8, 1.2, 0.8, 0.08);
        broadcastParticles(server, ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 2.0, this.getZ(), 60, 2.0, 1.0, 2.0, 0.02);
        Component msg = Component.translatable("message.shuko_boss.summoned").withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        for (ServerPlayer player : this.playersInRange(GLOBAL_RANGE)) {
            player.displayClientMessage(msg, false);
        }
        if (summoner != null && !summoner.isCreative() && !summoner.isSpectator()) {
            this.setTarget(summoner);
        }
    }

    // =============================================================================================================
    // Boss bar (multiplayer)
    // =============================================================================================================
    private void updateBossBarPlayers() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        for (ServerPlayer player : server.players()) {
            double d = player.distanceToSqr(this);
            if (d <= GLOBAL_RANGE * GLOBAL_RANGE) {
                this.bossEvent.addPlayer(player);
            } else if (d > 160.0 * 160.0) {
                this.bossEvent.removePlayer(player);
            }
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(name != null ? name : Component.translatable("entity.shuko_boss.shuko"));
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        this.bossEvent.removeAllPlayers();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide) {
            this.bossEvent.setProgress(0.0F);
            this.rainTicks = 0;
            Component msg = Component.translatable("message.shuko_boss.defeated").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            for (ServerPlayer player : this.playersInRange(GLOBAL_RANGE)) {
                player.displayClientMessage(msg, false);
            }
        }
    }

    // =============================================================================================================
    // Damage / misc overrides
    // =============================================================================================================
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() == this || source.getEntity() instanceof ShukoEntity) {
            return false; // own arrows / foxfire
        }
        if (source.is(DamageTypes.IN_WALL)) {
            LivingEntity target = this.getTarget();
            if (target != null) {
                this.teleportNear(target, false);
            }
            return false;
        }
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide) {
            this.updatePhase();
        }
        return result;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public int getExperienceReward() {
        return XP_REWARD;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.SHUKO_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SHUKO_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.SHUKO_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 1.5F;
    }

    // =============================================================================================================
    // Save data
    // =============================================================================================================
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ShukoPhase", this.getPhase());
        tag.putInt("GlobalCooldown", this.globalCooldown);
        tag.putInt("RainCooldown", this.rainCooldown);
        tag.putInt("RainTicks", this.rainTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("ShukoPhase")) {
            this.setPhase(Mth.clamp(tag.getInt("ShukoPhase"), 1, 3));
        }
        this.globalCooldown = tag.getInt("GlobalCooldown");
        this.rainCooldown = tag.getInt("RainCooldown");
        this.rainTicks = tag.getInt("RainTicks");
        if (this.hasCustomName()) {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    // =============================================================================================================
    // GeckoLib
    // =============================================================================================================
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

        AnimationController<ShukoEntity> actionController = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String key : ShukoAnimations.ACTIONS) {
            actionController.triggerableAnim(key, RawAnimation.begin().thenPlay(ShukoAnimations.name(key)));
        }
        controllers.add(actionController);
    }

    private PlayState movementPredicate(AnimationState<ShukoEntity> state) {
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

    // =============================================================================================================
    // Inner types
    // =============================================================================================================
    enum Action {
        NONE(0, null),
        MELEE(12, ShukoAnimations.MELEE),
        BOW(26, ShukoAnimations.BOW),
        RAIN_CAST(30, ShukoAnimations.CAST),
        GLOBAL_CHARGE(60, ShukoAnimations.CHARGE),
        GLOBAL_RELEASE(20, ShukoAnimations.RELEASE),
        BACKSTEP(12, ShukoAnimations.BACKSTEP);

        final int duration;
        @Nullable
        final String anim;

        Action(int duration, @Nullable String anim) {
            this.duration = duration;
            this.anim = anim;
        }
    }

    /** Single goal that owns movement + look while Shuko has a target; delegates to {@link #combatTick}. */
    static class ShukoCombatGoal extends Goal {
        private final ShukoEntity shuko;

        ShukoCombatGoal(ShukoEntity shuko) {
            this.shuko = shuko;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.shuko.getTarget();
            return target != null && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public void start() {
            this.shuko.setAggressive(true);
        }

        @Override
        public void stop() {
            this.shuko.setAggressive(false);
            this.shuko.getNavigation().stop();
            this.shuko.action = Action.NONE;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = this.shuko.getTarget();
            if (target != null) {
                this.shuko.combatTick(target);
            }
        }
    }
}
