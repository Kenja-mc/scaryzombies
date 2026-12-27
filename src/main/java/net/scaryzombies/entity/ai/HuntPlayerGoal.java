package net.scaryzombies.entity.ai;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.Noise;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

/** Targets a player the zombie senses, calls the horde, and turns a lost player into a place to search. */
public class HuntPlayerGoal extends Goal {
    /** Tries to spot a player on one check in five. Goals of a mob are checked every other tick, so that is about every ten ticks. */
    private static final int SCAN_INTERVAL = 5;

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
        double nearestDistance = Double.MAX_VALUE;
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
        // Goals of a mob are checked every other tick, so this counts half ticks to last memoryTicks.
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

    private boolean isHuntable(Player player) {
        return zombie.canAttack(player) && player.level() == zombie.level();
    }
}
