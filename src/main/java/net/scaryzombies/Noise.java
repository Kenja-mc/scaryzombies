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

public final class Noise {
    private static final double SAME_PLACE = 3.0;

    public static final DataMapType<GameEvent, Integer> LOUDNESS =
            DataMapType.builder(ScaryZombiesMod.id("loudness"), Registries.GAME_EVENT, Codec.intRange(0, 128)).build();

    static void onGameEvent(VanillaGameEvent event) {
        Holder<GameEvent> sound = event.getVanillaEvent();
        double range = range(sound);
        if (range <= 0.0 || !(event.getLevel() instanceof ServerLevel level) || isOnWool(event)) {
            return;
        }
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

    public static void alert(ServerLevel level, Vec3 center, double range, Vec3 destination) {
        AABB area = AABB.ofSize(center, range * 2.0, range * 2.0, range * 2.0);
        for (ScaryZombie zombie : level.getEntitiesOfClass(ScaryZombie.class, area,
                zombie -> zombie.getTarget() == null && zombie.distanceToSqr(center) <= range * range
                        && !isAlreadyGoingTo(zombie, destination) && !isBehindWool(zombie, center))) {
            zombie.investigate(destination);
        }
    }

    private static boolean isAlreadyGoingTo(ScaryZombie zombie, Vec3 destination) {
        return zombie.getLead() != null && zombie.getLead().closerThan(destination, SAME_PLACE);
    }

    private static boolean isOnWool(VanillaGameEvent event) {
        BlockState block = event.getContext().affectedState();
        return block != null && block.is(BlockTags.DAMPENS_VIBRATIONS);
    }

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
