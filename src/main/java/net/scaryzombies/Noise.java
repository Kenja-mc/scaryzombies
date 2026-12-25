package net.scaryzombies;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

/** Turns vanilla game events caused by players into noises that zombies come to investigate. */
public final class Noise {
    /** How many blocks away each game event is heard. Events without an entry are silent. */
    public static final DataMapType<GameEvent, Integer> LOUDNESS =
            DataMapType.builder(ScaryZombiesMod.id("loudness"), Registries.GAME_EVENT, Codec.intRange(0, 128)).build();

    static void onGameEvent(VanillaGameEvent event) {
        Holder<GameEvent> sound = event.getVanillaEvent();
        double range = range(sound);
        if (range <= 0.0 || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        // Zombies react to any explosion, but otherwise only to players. Without this they would chase their own footsteps.
        if (!sound.is(GameEvent.EXPLODE.key())) {
            Player player = playerBehind(event.getCause());
            if (player == null || player.isCreative() || player.isSpectator() || isQuiet(sound, player) || isProjectileHittingMob(event)) {
                return;
            }
        }
        alert(level, event.getEventPosition(), range, event.getEventPosition());
    }

    public static double range(Holder<GameEvent> sound) {
        Integer loudness = sound.getData(LOUDNESS);
        return loudness == null ? 0.0 : loudness * ScaryZombiesConfig.NOISE.get();
    }

    /** Sends every zombie within {@code range} of {@code center} that has no target to search {@code destination}. */
    public static void alert(ServerLevel level, Vec3 center, double range, Vec3 destination) {
        AABB area = AABB.ofSize(center, range * 2.0, range * 2.0, range * 2.0);
        for (ScaryZombie zombie : level.getEntitiesOfClass(ScaryZombie.class, area, zombie -> zombie.distanceToSqr(center) <= range * range)) {
            zombie.investigate(destination);
        }
    }

    private static boolean isQuiet(Holder<GameEvent> sound, Player player) {
        if (sound.is(GameEvent.STEP.key())) {
            return !player.isSprinting();
        }
        return sound.is(GameEvent.HIT_GROUND.key()) && player.isShiftKeyDown();
    }

    /** A hit zombie already sends the horde after the shooter. The impact would send them back to where the projectile landed. */
    private static boolean isProjectileHittingMob(VanillaGameEvent event) {
        return event.getVanillaEvent().is(GameEvent.PROJECTILE_LAND.key()) && event.getContext().affectedState() == null;
    }

    @Nullable
    private static Player playerBehind(@Nullable Entity cause) {
        if (cause instanceof TraceableEntity traceable) {
            cause = traceable.getOwner();
        }
        return cause instanceof Player player ? player : null;
    }

    private Noise() {
    }
}
