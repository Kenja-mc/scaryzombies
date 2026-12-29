package net.scaryzombies.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;

public class ChaseGoal extends MeleeAttackGoal {
    private static final double STRAIGHT_RUN_RANGE = 4.0;
    private static final double TOUCHING = 0.6;
    private static final int TICKS_PER_ATTACK = 20;
    private static final int MIN_RECOVERY = 5;

    private final ScaryZombie zombie;
    private final double speed;
    private final Windup windup;
    private boolean runningStraight;
    private int readyAt;

    public ChaseGoal(ScaryZombie zombie, double speed) {
        super(zombie, speed, true);
        this.zombie = zombie;
        this.speed = speed;
        this.windup = new Windup(zombie, speed);
    }

    @Override
    public void stop() {
        super.stop();
        windup.cancel();
    }

    @Override
    protected boolean isTimeToAttack() {
        return mob.tickCount >= readyAt;
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target) {
        if (canPerformAttack(target)) {
            windup.start(target);
        }
    }

    @Override
    public void tick() {
        if (windup.isActive()) {
            windup.tick();
            if (!windup.isActive()) {
                readyAt = mob.tickCount + Math.max(MIN_RECOVERY, TICKS_PER_ATTACK - ScaryZombiesConfig.WINDUP_TICKS.get());
            }
            return;
        }
        super.tick();
        LivingEntity target = mob.getTarget();
        if (target == null || windup.isActive()) {
            return;
        }
        Vec3 destination = target.position().add(Lag.unseenMovement(zombie, target));
        if (mob.getBlockY() == target.getBlockY() && canRunStraightTo(destination) && mob.getSensing().hasLineOfSight(target)) {
            runningStraight = true;
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(destination.x, destination.y, destination.z, speed);
        } else if (runningStraight) {
            runningStraight = false;
            mob.getNavigation().moveTo(target, speed);
        }
    }

    private boolean canRunStraightTo(Vec3 destination) {
        double distance = mob.position().distanceTo(destination);
        if (distance > STRAIGHT_RUN_RANGE || distance < TOUCHING) {
            return false;
        }
        Vec3 way = destination.subtract(mob.position());
        for (double step = 1.0; step < distance; step++) {
            if (WalkNodeEvaluator.getPathTypeStatic(mob, BlockPos.containing(mob.position().add(way.scale(step / distance)))) != PathType.WALKABLE) {
                return false;
            }
        }
        return true;
    }
}
