package net.scaryzombies.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;
import org.jetbrains.annotations.Nullable;

/** Decides whether a zombie can sense a player. */
public final class Senses {
    private static final double MOVING_SPEED_SQR = 0.001;

    /** Can the zombie find a player it is not chasing yet? */
    public static boolean notices(ScaryZombie zombie, Player player) {
        return senses(zombie, player, visibility(zombie, player));
    }

    /** Can the zombie keep track of a player it is chasing? Ducking does not help here: the player has to break line of sight. */
    public static boolean tracks(ScaryZombie zombie, Player player) {
        return senses(zombie, player, Math.max(visibility(zombie, player), ScaryZombiesConfig.STANDING.get()));
    }

    private static boolean senses(ScaryZombie zombie, Player player, double visibility) {
        double distance = zombie.distanceTo(player);
        return distance <= ScaryZombiesConfig.SMELL_RANGE.get()
                || distance <= zombie.getAttributeValue(Attributes.FOLLOW_RANGE) * visibility && hasClearView(zombie, player);
    }

    /** How visible the player is. 1.0 is a player walking in daylight. Without a zombie, this is what any zombie would see. */
    public static double visibility(@Nullable ScaryZombie zombie, Player player) {
        // Covers invisibility and other mods' changes. Vanilla's own sneaking factor is taken out, as the config sets that.
        double visibility = player.getVisibilityPercent((ServerLevel) player.level(), zombie);
        if (player.isDiscrete()) {
            visibility /= 0.8;
        }

        if (player.isSprinting()) {
            visibility *= ScaryZombiesConfig.SPRINTING.get();
        } else if (player.isVisuallyCrawling()) {
            visibility *= ScaryZombiesConfig.CRAWLING.get();
        } else if (player.isShiftKeyDown()) {
            visibility *= ScaryZombiesConfig.SNEAKING.get();
        } else {
            visibility *= ScaryZombiesConfig.STANDING.get();
        }

        if (player.getKnownMovement().horizontalDistanceSqr() < MOVING_SPEED_SQR) {
            visibility *= ScaryZombiesConfig.MOTIONLESS.get();
        }
        if (player.level().isDarkOutside()) {
            visibility *= ScaryZombiesConfig.NIGHT.get();
        }
        if (player.level().isRainingAt(player.blockPosition())) {
            visibility *= ScaryZombiesConfig.RAIN.get();
        }
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(Items.ZOMBIE_HEAD)) {
            visibility *= ScaryZombiesConfig.ZOMBIE_HEAD.get();
        }
        return visibility;
    }

    /** Unlike {@link ScaryZombie#hasLineOfSight}, this sees through glass. Attacks still use the vanilla check. */
    private static boolean hasClearView(ScaryZombie zombie, Player player) {
        ClipContext ray = new ClipContext(zombie.getEyePosition(), player.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, zombie);
        return zombie.level().clip(ray).getType() == HitResult.Type.MISS;
    }

    private Senses() {
    }
}
