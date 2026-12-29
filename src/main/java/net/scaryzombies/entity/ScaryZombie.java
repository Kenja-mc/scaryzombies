package net.scaryzombies.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.Noise;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ai.ChaseGoal;
import net.scaryzombies.entity.ai.HordeNavigation;
import net.scaryzombies.entity.ai.HordeWanderGoal;
import net.scaryzombies.entity.ai.HuntPlayerGoal;
import net.scaryzombies.entity.ai.InvestigateGoal;
import net.scaryzombies.entity.ai.Lag;
import org.jetbrains.annotations.Nullable;

public class ScaryZombie extends Zombie {
    public static final float STRIKE_AT = 2.0F / 3.0F;
    private static final int ARROW_SLOWNESS_TICKS = 60;

    @Nullable
    private Vec3 lead;

    public ScaryZombie(EntityType<? extends ScaryZombie> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0.0F);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(ScaryZombiesConfig.SIGHT_RANGE.get());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(ScaryZombiesConfig.HEALTH.get());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(ScaryZombiesConfig.DAMAGE.get());
        setHealth(getMaxHealth());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.FOLLOW_RANGE, 35.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 0.5)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new ChaseGoal(this, ScaryZombiesConfig.CHASE_SPEED.get()));
        goalSelector.addGoal(5, new InvestigateGoal(this, ScaryZombiesConfig.SEARCH_SPEED.get(), ScaryZombiesConfig.WANDER_SPEED.get()));
        goalSelector.addGoal(7, new HordeWanderGoal(this, ScaryZombiesConfig.WANDER_SPEED.get()));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this, Player.class));
        targetSelector.addGoal(2, new HuntPlayerGoal(this));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, false));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new HordeNavigation(this, level);
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        Vec3 movement = Lag.unseenMovement(this, target);
        double reach = ScaryZombiesConfig.REACH.get();
        return isInReach(getBoundingBox(), target.getBoundingBox().move(movement), movement.equals(Vec3.ZERO) ? Math.min(reach, ScaryZombiesConfig.START_RANGE.get()) : reach);
    }

    public static boolean isInReach(AABB body, AABB other, double reach) {
        double x = Math.max(0.0, Math.max(body.minX - other.maxX, other.minX - body.maxX));
        double z = Math.max(0.0, Math.max(body.minZ - other.maxZ, other.minZ - body.maxZ));
        return x * x + z * z <= reach * reach && body.minY < other.maxY && other.minY < body.maxY;
    }

    @Override
    public void push(Entity other) {
        if (!isRunningAfter(other)) {
            super.push(other);
        }
    }

    @Override
    protected void doPush(Entity other) {
        if (!isRunningAfter(other)) {
            super.doPush(other);
        }
    }

    private boolean isRunningAfter(Entity other) {
        return other == getTarget() && !Lag.unseenMovement(this, getTarget()).equals(Vec3.ZERO);
    }

    public boolean isPathPostponed() {
        return getNavigation() instanceof HordeNavigation navigation && navigation.wasPostponed();
    }

    public void investigate(Vec3 position) {
        if (getTarget() == null) {
            lead = position;
        }
    }

    @Nullable
    public Vec3 getLead() {
        return lead;
    }

    public void forgetLead() {
        lead = null;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            onHurt(level, source);
        }
        return hurt;
    }

    private void onHurt(ServerLevel level, DamageSource source) {
        if (source.getDirectEntity() instanceof AbstractArrow) {
            addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ARROW_SLOWNESS_TICKS, 1));
        }
        if (source.getEntity() instanceof Player player && canAttack(player)) {
            investigate(player.position());
            Noise.alert(level, position(), Noise.range(GameEvent.ENTITY_DAMAGE), player.position());
        }
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return super.isInvulnerableTo(level, source) || source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypes.LAVA);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason spawnType, @Nullable SpawnGroupData groupData) {
        return super.finalizeSpawn(level, difficulty, spawnType, new ZombieGroupData(false, false));
    }

    @Override
    protected void handleAttributes(float difficulty, EntitySpawnReason spawnType) {
    }

    @Override
    public boolean isBaby() {
        return false;
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    protected boolean convertsWhenFreezing() {
        return false;
    }

    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.HUSK_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.HUSK_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.HUSK_DEATH;
    }

    @Override
    protected SoundEvent getStepSound() {
        return SoundEvents.HUSK_STEP;
    }
}
