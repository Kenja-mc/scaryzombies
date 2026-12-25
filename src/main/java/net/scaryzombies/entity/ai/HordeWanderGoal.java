package net.scaryzombies.entity.ai;

import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

/**
 * Wanders as part of a group. The zombie with the lowest entity id nearby leads and the others drift towards it,
 * so groups form, merge and replace a dead leader without any stored state.
 */
public class HordeWanderGoal extends RandomStrollGoal {
    private static final double CLOSE_TO_LEADER = 5.0;

    public HordeWanderGoal(ScaryZombie zombie, double speed) {
        super(zombie, speed);
    }

    @Nullable
    @Override
    protected Vec3 getPosition() {
        ScaryZombie leader = findLeader();
        if (leader == null) {
            return LandRandomPos.getPos(mob, 10, 7);
        }
        return mob.closerThan(leader, CLOSE_TO_LEADER)
                ? LandRandomPos.getPos(mob, 5, 3)
                : LandRandomPos.getPosTowards(mob, 10, 7, leader.position());
    }

    @Nullable
    private ScaryZombie findLeader() {
        ScaryZombie leader = null;
        int lowestId = mob.getId();
        for (ScaryZombie other : mob.level().getEntitiesOfClass(ScaryZombie.class, mob.getBoundingBox().inflate(ScaryZombiesConfig.GROUP_RANGE.get()))) {
            if (other.getId() < lowestId) {
                leader = other;
                lowestId = other.getId();
            }
        }
        return leader;
    }
}
