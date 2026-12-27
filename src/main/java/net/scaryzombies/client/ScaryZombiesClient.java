package net.scaryzombies.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.scaryzombies.ScaryZombiesMod;

@Mod(value = ScaryZombiesMod.MOD_ID, dist = Dist.CLIENT)
public final class ScaryZombiesClient {
    private static final DependentDeferredRegister.EntityRenderers ENTITY_RENDERERS =
            DependentDeferredRegister.createEntityRenderers(ScaryZombiesMod.MOD_ID);

    static {
        ENTITY_RENDERERS.registerRenderer(ScaryZombiesMod.SCARY_ZOMBIE, ScaryZombieRenderer::new);
    }

    public ScaryZombiesClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        container.registerConfig(ModConfig.Type.CLIENT, VisibilityBar.SPEC);
        ENTITY_RENDERERS.register(modBus);
        modBus.addListener(RegisterHudLayersEvent.class,
                event -> event.registerAbove(VanillaHudLayers.HOTBAR, VisibilityBar.ID, VisibilityBar::render));
    }
}
