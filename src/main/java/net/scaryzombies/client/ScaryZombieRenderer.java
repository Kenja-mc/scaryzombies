package net.scaryzombies.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.AbstractZombieRenderer;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.scaryzombies.ScaryZombiesMod;

public class ScaryZombieRenderer extends AbstractZombieRenderer<Zombie, ZombieRenderState, ZombieModel<ZombieRenderState>> {
    private static final Identifier TEXTURE = ScaryZombiesMod.id("textures/entity/scary_zombie.png");
    private static final float SCALE = 1.0625F;

    public ScaryZombieRenderer(EntityRendererProvider.Context context) {
        this(context, new ScaryZombieModel(context.bakeLayer(ModelLayers.ZOMBIE)),
                ArmorModelSet.bake(ModelLayers.ZOMBIE_ARMOR, context.getModelSet(), ScaryZombieModel::new));
    }

    private ScaryZombieRenderer(EntityRendererProvider.Context context, ScaryZombieModel model, ArmorModelSet<ZombieModel<ZombieRenderState>> armor) {
        super(context, model, model, armor, armor);
    }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    @Override
    protected void scale(ZombieRenderState state, PoseStack poseStack) {
        poseStack.scale(SCALE, SCALE, SCALE);
        super.scale(state, poseStack);
    }

    @Override
    public Identifier getTextureLocation(ZombieRenderState state) {
        return TEXTURE;
    }
}
