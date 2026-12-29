package net.scaryzombies.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

final class Windup {
    private static final double MOVING_SPEED_SQR = 0.001;
    private static final double COMING_CLOSER = -0.5;
    private static final double GROUND_FRICTION = 0.46;

    private final ScaryZombie zombie;
    private final double speed;
    @Nullable
    private LivingEntity target;
    private Vec3 heading = Vec3.ZERO;
    private double pace;
    private AABB seenBody;
    private int ticks;
    private int strikeTick;
    private int landTick;

    Windup(ScaryZombie zombie, double speed) {
        this.zombie = zombie;
        this.speed = speed;
    }

    boolean isActive() {
        return target != null;
    }

    void start(LivingEntity target) {
        this.target = target;
        int length = ScaryZombiesConfig.WINDUP_TICKS.get();
        ticks = 0;
        strikeTick = length + 1;
        landTick = strikeTick + Lag.ticks(target);
        seenBody = zombie.getBoundingBox();
        heading = headingAfter(target);
        pace = Math.min(speed, Math.sqrt(target.getKnownMovement().horizontalDistance() * GROUND_FRICTION) / zombie.getAttributeValue(Attributes.MOVEMENT_SPEED));
        zombie.getNavigation().stop();
        zombie.swing(InteractionHand.MAIN_HAND, new SwingAnimation(SwingAnimationType.WHACK, Math.round(length / ScaryZombie.STRIKE_AT)));
        zombie.playSound(SoundEvents.HUSK_AMBIENT, 0.7F, 1.4F);
    }

    void cancel() {
        target = null;
    }

    void tick() {
        ticks++;
        zombie.getLookControl().setLookAt(target, 30.0F, 30.0F);
        keepUp();
        if (ticks == strikeTick - zombie.getType().updateInterval()) {
            seenBody = zombie.getBoundingBox();
        }
        if (ticks >= landTick) {
            land();
            target = null;
        }
    }

    private void keepUp() {
        if (heading == Vec3.ZERO || zombie.getBoundingBox().intersects(target.getBoundingBox().move(Lag.unseenMovement(zombie, target)))) {
            return;
        }
        Vec3 next = zombie.position().add(heading);
        if (WalkNodeEvaluator.getPathTypeStatic(zombie, BlockPos.containing(next)) == PathType.WALKABLE) {
            zombie.getMoveControl().setWantedPosition(next.x, next.y, next.z, pace);
        }
    }

    private void land() {
        if (target.isAlive() && ScaryZombie.isInReach(seenBody, target.getBoundingBox(), ScaryZombiesConfig.REACH.get()) && zombie.getSensing().hasLineOfSight(target)) {
            zombie.doHurtTarget((ServerLevel) zombie.level(), target);
        } else {
            zombie.playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.7F, 0.8F);
        }
    }

    private Vec3 headingAfter(LivingEntity target) {
        Vec3 movement = target.getKnownMovement().horizontal();
        Vec3 toTarget = target.position().add(Lag.unseenMovement(zombie, target)).subtract(zombie.position()).horizontal().normalize();
        return movement.lengthSqr() > MOVING_SPEED_SQR && movement.normalize().dot(toTarget) > COMING_CLOSER ? movement.normalize() : Vec3.ZERO;
    }
}
