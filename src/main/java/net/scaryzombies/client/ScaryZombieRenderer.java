package net.scaryzombies.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Zombie;
import net.scaryzombies.ScaryZombiesMod;

public class ScaryZombieRenderer extends ZombieRenderer {
    private static final ResourceLocation TEXTURE = ScaryZombiesMod.id("textures/entity/scary_zombie.png");
    private static final float SCALE = 1.0625F;

    public ScaryZombieRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void scale(Zombie zombie, PoseStack poseStack, float partialTick) {
        poseStack.scale(SCALE, SCALE, SCALE);
        super.scale(zombie, poseStack, partialTick);
    }

    @Override
    public ResourceLocation getTextureLocation(Zombie zombie) {
        return TEXTURE;
    }
}
