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

public final class Senses {
    private static final double MOVING_SPEED_SQR = 0.001;

    public static boolean notices(ScaryZombie zombie, Player player) {
        return senses(zombie, player, visibility(zombie, player));
    }

    public static boolean tracks(ScaryZombie zombie, Player player) {
        return senses(zombie, player, Math.max(visibility(zombie, player), ScaryZombiesConfig.STANDING.get()));
    }

    private static boolean senses(ScaryZombie zombie, Player player, double visibility) {
        double distance = zombie.distanceTo(player);
        return distance <= ScaryZombiesConfig.SMELL_RANGE.get()
                || distance <= zombie.getAttributeValue(Attributes.FOLLOW_RANGE) * visibility && hasClearView(zombie, player);
    }

    public static double visibility(@Nullable ScaryZombie zombie, Player player) {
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

    private static boolean hasClearView(ScaryZombie zombie, Player player) {
        ClipContext ray = new ClipContext(zombie.getEyePosition(), player.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, zombie);
        return zombie.level().clip(ray).getType() == HitResult.Type.MISS;
    }

    private Senses() {
    }
}
