package net.scaryzombies.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.scaryzombies.ScaryZombiesMod;

@Mod(value = ScaryZombiesMod.MOD_ID, dist = Dist.CLIENT)
public final class ScaryZombiesClient {
    public ScaryZombiesClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerEntityRenderer(ScaryZombiesMod.SCARY_ZOMBIE.get(), ScaryZombieRenderer::new));
    }
}
