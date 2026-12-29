package net.scaryzombies.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.util.Mth;
import net.scaryzombies.entity.ScaryZombie;

public class ScaryZombieModel extends ZombieModel<ZombieRenderState> {
    private static final Pose CHASING = new Pose(-1.4F, 0.0F, 0.0F);
    private static final Pose RAISED = new Pose(-2.5F, -0.7F, -0.2F);
    private static final Pose STRUCK = new Pose(-1.1F, 0.0F, 0.35F);
    private static final float RAISED_AT = 0.3F;
    private static final float SLAM_AT = ScaryZombie.STRIKE_AT - 0.12F;
    private static final float FEET = 24.0F;

    private record Pose(float arms, float spread, float lean) {
        Pose towards(Pose other, float progress) {
            float amount = Mth.smoothstep(Math.clamp(progress, 0.0F, 1.0F));
            return new Pose(Mth.lerp(amount, arms, other.arms), Mth.lerp(amount, spread, other.spread), Mth.lerp(amount, lean, other.lean));
        }
    }

    public ScaryZombieModel(ModelPart root) {
        super(root);
    }

    @Override
    protected void setupAttackAnimation(ZombieRenderState state) {
        Pose pose = poseAt(state.swingAnimation);
        rightArm.xRot = pose.arms;
        rightArm.yRot = -0.1F;
        rightArm.zRot = pose.spread;
        leftArm.xRot = pose.arms;
        leftArm.yRot = 0.1F;
        leftArm.zRot = -pose.spread;
        root.xRot = pose.lean;
        root.y = FEET * (1.0F - Mth.cos(pose.lean));
        root.z = -FEET * Mth.sin(pose.lean);
        rightLeg.xRot -= pose.lean;
        leftLeg.xRot -= pose.lean;
    }

    private static Pose poseAt(float swing) {
        if (swing < SLAM_AT) {
            return CHASING.towards(RAISED, swing / RAISED_AT);
        }
        if (swing < ScaryZombie.STRIKE_AT) {
            return RAISED.towards(STRUCK, (swing - SLAM_AT) / (ScaryZombie.STRIKE_AT - SLAM_AT));
        }
        return STRUCK.towards(CHASING, (swing - ScaryZombie.STRIKE_AT) / (1.0F - ScaryZombie.STRIKE_AT));
    }
}
