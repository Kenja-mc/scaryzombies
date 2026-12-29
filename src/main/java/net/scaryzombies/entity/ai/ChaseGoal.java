package net.scaryzombies.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.entity.ScaryZombie;

/**
 * The vanilla zombie attack, but it runs straight at a target that is close. Vanilla follows a path to where the target was
 * and pauses there before it plans again, so it never catches someone who simply walks away.
 */
public class ChaseGoal extends ZombieAttackGoal {
    private static final double STRAIGHT_RUN_RANGE = 4.0;
    private static final double TOUCHING = 1.0;

    private final double speed;
    private boolean runningStraight;

    public ChaseGoal(ScaryZombie zombie, double speed) {
        super(zombie, speed, true);
        this.speed = speed;
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        if (canRunStraightAt(target)) {
            runningStraight = true;
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speed);
        } else if (runningStraight) {
            runningStraight = false;
            mob.getNavigation().moveTo(target, speed);
        }
    }

    /** True if the target is near, on the same level, in sight, and every block on the way is safe to walk on. */
    private boolean canRunStraightAt(LivingEntity target) {
        double distance = mob.distanceTo(target);
        if (distance > STRAIGHT_RUN_RANGE || distance < TOUCHING || mob.getBlockY() != target.getBlockY()
                || !mob.getSensing().hasLineOfSight(target)) {
            return false;
        }
        Vec3 way = target.position().subtract(mob.position());
        for (double step = 1.0; step < distance; step++) {
            if (WalkNodeEvaluator.getPathTypeStatic(mob, BlockPos.containing(mob.position().add(way.scale(step / distance)))) != PathType.WALKABLE) {
                return false;
            }
        }
        return true;
    }
}
