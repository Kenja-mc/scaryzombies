package net.scaryzombies.entity.ai;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;

public final class Lag {
    private static final float MILLIS_PER_TICK = 50.0F;
    private static final int PACKET_TICKS = 1;
    private static final double SPRINT_SPEED = 0.3;

    public static int ticks(LivingEntity target) {
        return target instanceof ServerPlayer player
                ? Math.min(ScaryZombiesConfig.MAX_LAG_TICKS.get(), PACKET_TICKS + Mth.ceil(player.connection.latency() / MILLIS_PER_TICK))
                : 0;
    }

    public static Vec3 unseenMovement(ScaryZombie zombie, LivingEntity target) {
        if (!(target instanceof ServerPlayer)) {
            return Vec3.ZERO;
        }
        Vec3 movement = target.getKnownMovement().horizontal();
        double speed = movement.length();
        return movement.scale(Math.min(1.0, SPRINT_SPEED / Math.max(speed, SPRINT_SPEED)) * (ticks(target) + zombie.getType().updateInterval()));
    }

    private Lag() {
    }
}
