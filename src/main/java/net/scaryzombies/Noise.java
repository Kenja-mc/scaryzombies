package net.scaryzombies;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipBlockStateContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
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
        if (range <= 0.0 || !(event.getLevel() instanceof ServerLevel level) || isOnWool(event)) {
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

    /** Sends every zombie that hears a noise at {@code center} and has no target to search {@code destination}. */
    public static void alert(ServerLevel level, Vec3 center, double range, Vec3 destination) {
        AABB area = AABB.ofSize(center, range * 2.0, range * 2.0, range * 2.0);
        for (ScaryZombie zombie : level.getEntitiesOfClass(ScaryZombie.class, area, 
                zombie -> zombie.getTarget() == null && zombie.distanceToSqr(center) <= range * range && !isBehindWool(zombie, center))) {
            zombie.investigate(destination);
        }
    }

    /** Steps, landings and block changes on wool or carpet are silent, like they are to a warden. */
    private static boolean isOnWool(VanillaGameEvent event) {
        BlockState block = event.getContext().affectedState();
        return block != null && block.is(BlockTags.DAMPENS_VIBRATIONS);
    }

    /** Wool between a noise and a zombie stops the noise. Like a warden, this goes from the middle of one block to another. */
    private static boolean isBehindWool(ScaryZombie zombie, Vec3 noise) {
        Vec3 from = Vec3.atCenterOf(BlockPos.containing(noise));
        Vec3 to = Vec3.atCenterOf(BlockPos.containing(zombie.getEyePosition()));
        ClipBlockStateContext line = new ClipBlockStateContext(from, to, block -> block.is(BlockTags.OCCLUDES_VIBRATION_SIGNALS));
        return zombie.level().isBlockInLine(line).getType() == HitResult.Type.BLOCK;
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
