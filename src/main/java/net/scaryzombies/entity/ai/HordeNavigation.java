package net.scaryzombies.entity.ai;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

public class HordeNavigation extends GroundPathNavigation {
    private static final long CHASE_NANOS_PER_TICK = 8_000_000L;
    private static final long IDLE_NANOS_PER_TICK = 4_000_000L;

    private static int currentTick;
    private static long nanosThisTick;

    private boolean postponed;

    public HordeNavigation(ScaryZombie zombie, Level level) {
        super(zombie, level);
    }

    public boolean wasPostponed() {
        return postponed;
    }

    @Override
    public void recomputePath() {
        Path current = path;
        super.recomputePath();
        if (current != null && postponed && path == null) {
            path = current;
            hasDelayedRecomputation = true;
        }
    }

    @Nullable
    @Override
    protected Path createPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy, float followRange) {
        MinecraftServer server = level.getServer();
        if (server.getTickCount() != currentTick) {
            currentTick = server.getTickCount();
            nanosThisTick = 0L;
        }
        postponed = nanosThisTick >= (mob.getTarget() == null ? IDLE_NANOS_PER_TICK : CHASE_NANOS_PER_TICK);
        if (postponed) {
            return isDone() ? null : path;
        }
        long start = System.nanoTime();
        Path created = super.createPath(targets, regionOffset, offsetUpward, accuracy, followRange);
        nanosThisTick += System.nanoTime() - start;
        return created;
    }
}
