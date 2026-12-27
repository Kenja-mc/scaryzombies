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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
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
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.Noise;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ai.ChaseGoal;
import net.scaryzombies.entity.ai.HordeNavigation;
import net.scaryzombies.entity.ai.HordeWanderGoal;
import net.scaryzombies.entity.ai.HuntPlayerGoal;
import net.scaryzombies.entity.ai.InvestigateGoal;
import org.jetbrains.annotations.Nullable;

/** A zombie that hunts by sight, sound and smell, and searches for players it has lost. */
public class ScaryZombie extends Zombie {
    private static final int ARROW_SLOWNESS_TICKS = 60;

    /** The place this zombie wants to search, or null if it has no clue where a player is. */
    @Nullable
    private Vec3 lead;

    public ScaryZombie(EntityType<? extends ScaryZombie> type, Level level) {
        super(type, level);
        // Vanilla zombies path around water, which makes any pond a safe spot.
        setPathfindingMalus(PathType.WATER, 0.0F);
        // Saved values and summon commands are applied after this, so they win over the config.
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(ScaryZombiesConfig.SIGHT_RANGE.get());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(ScaryZombiesConfig.HEALTH.get());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(ScaryZombiesConfig.DAMAGE.get());
        setHealth(getMaxHealth());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                // The config sets the real range. This value only limits how long a zombie may search for one path.
                .add(Attributes.FOLLOW_RANGE, 35.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 0.5)
                .add(Attributes.ARMOR, 2.0)
                // Vanilla reinforcements are plain zombies that appear from nowhere. Scary zombies call real ones instead.
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new ChaseGoal(this, ScaryZombiesConfig.CHASE_SPEED.get()));
        goalSelector.addGoal(5, new InvestigateGoal(this, ScaryZombiesConfig.SEARCH_SPEED.get(), ScaryZombiesConfig.WANDER_SPEED.get()));
        goalSelector.addGoal(7, new HordeWanderGoal(this, ScaryZombiesConfig.WANDER_SPEED.get()));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        // Player attacks are left out: they give the zombie a lead (see onHurt), not perfect knowledge of the attacker.
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Player.class));
        targetSelector.addGoal(2, new HuntPlayerGoal(this));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, false));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new HordeNavigation(this, level);
    }

    /** True if this zombie still has to wait for its turn to plan a path. */
    public boolean isPathPostponed() {
        // While riding a mob, this is the navigation of that mob.
        return getNavigation() instanceof HordeNavigation navigation && navigation.wasPostponed();
    }

    /** Sends the zombie to search a position. Ignored while it is already attacking something. */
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

    /** Fire does nothing, but lava still kills. */
    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return super.isInvulnerableTo(level, source) || source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypes.LAVA);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason spawnType, @Nullable SpawnGroupData groupData) {
        return super.finalizeSpawn(level, difficulty, spawnType, new ZombieGroupData(false, false));
    }

    /** Skips vanilla's random "leader" bonuses, which can more than double the follow range and so break stealth. */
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

    /** Vanilla zombies turn into frostbites in powder snow. */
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
