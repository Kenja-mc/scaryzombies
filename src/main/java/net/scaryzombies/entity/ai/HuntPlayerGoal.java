package net.scaryzombies.entity.ai;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.Noise;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

public class HuntPlayerGoal extends Goal {
    private static final int SCAN_INTERVAL = 5;
    private static final int SWITCH_INTERVAL = 20;
    private static final double MUCH_CLOSER = 0.6;

    private final ScaryZombie zombie;
    @Nullable
    private Player prey;
    private Vec3 lastSeen = Vec3.ZERO;
    private int unseenTicks;

    public HuntPlayerGoal(ScaryZombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (zombie.getRandom().nextInt(SCAN_INTERVAL) != 0) {
            return false;
        }
        prey = findNearestPrey();
        return prey != null;
    }

    @Nullable
    private Player findNearestPrey() {
        Player nearest = null;
        double nearestDistance = Mth.square(Senses.farthestNoticeable(zombie));
        for (Player player : zombie.level().players()) {
            double distance = zombie.distanceToSqr(player);
            if (distance < nearestDistance && zombie.canAttack(player) && Senses.notices(zombie, player)) {
                nearest = player;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    @Override
    public void start() {
        lastSeen = prey.position();
        unseenTicks = 0;
        zombie.forgetLead();
        zombie.setTarget(prey);
        zombie.playAmbientSound();
        Noise.alert((ServerLevel) zombie.level(), zombie.position(), ScaryZombiesConfig.CALL_RANGE.get(), lastSeen);
    }

    @Override
    public boolean canContinueToUse() {
        if (!isHuntable(prey)) {
            return false;
        }
        if (Senses.tracks(zombie, prey)) {
            lastSeen = prey.position();
            unseenTicks = 0;
            return true;
        }
        return ++unseenTicks <= reducedTickDelay(ScaryZombiesConfig.MEMORY_TICKS.get());
    }

    @Override
    public void stop() {
        zombie.setTarget(null);
        if (isHuntable(prey)) {
            zombie.investigate(lastSeen);
        }
        prey = null;
    }

    @Override
    public void tick() {
        if ((zombie.tickCount + zombie.getId()) % SWITCH_INTERVAL != 0) {
            return;
        }
        Player nearest = findNearestPrey();
        if (nearest != null && nearest != prey && (unseenTicks > 0 || zombie.distanceTo(nearest) < zombie.distanceTo(prey) * MUCH_CLOSER)) {
            prey = nearest;
            lastSeen = nearest.position();
            unseenTicks = 0;
            zombie.setTarget(nearest);
        }
    }

    private boolean isHuntable(Player player) {
        return zombie.canAttack(player) && player.level() == zombie.level();
    }
}
