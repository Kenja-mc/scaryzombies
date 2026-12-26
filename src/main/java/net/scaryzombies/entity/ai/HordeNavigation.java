package net.scaryzombies.entity.ai;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

/**
 * Limits how long all scary zombies together may plan paths in one server tick. One noise can wake hundreds of zombies, and if
 * they cannot reach it, each path takes the longest possible search. Without a limit that freezes the server.
 */
public class HordeNavigation extends GroundPathNavigation {
    /** For zombies that chase something. */
    private static final long CHASE_NANOS_PER_TICK = 8_000_000L;
    /** For all other zombies. Lower, so that they never use up the time of those that chase. */
    private static final long IDLE_NANOS_PER_TICK = 4_000_000L;

    // Shared by all zombies. Only the server thread plans paths.
    private static int currentTick;
    private static long nanosThisTick;

    private boolean postponed;

    public HordeNavigation(ScaryZombie zombie, Level level) {
        super(zombie, level);
    }

    /** True if there was no time left for the last path that was asked for. The zombie then keeps the path it had, if any. */
    public boolean wasPostponed() {
        return postponed;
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
