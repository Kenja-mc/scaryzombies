package net.scaryzombies;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import net.scaryzombies.entity.ScaryZombie;

@Mod(ScaryZombiesMod.MOD_ID)
public final class ScaryZombiesMod {
    public static final String MOD_ID = "scaryzombies";

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister<MapCodec<? extends BiomeModifier>> BIOME_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<ScaryZombie>> SCARY_ZOMBIE = ENTITY_TYPES.register("scary_zombie",
            () -> EntityType.Builder.of(ScaryZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .eyeHeight(1.74F)
                    .passengerAttachments(2.0125F)
                    .ridingOffset(-0.7F)
                    .clientTrackingRange(8)
                    .build("scary_zombie"));

    public static final DeferredItem<DeferredSpawnEggItem> SPAWN_EGG = ITEMS.register("scary_zombie_spawn_egg",
            () -> new DeferredSpawnEggItem(SCARY_ZOMBIE, 0x3B4A34, 0x7A1414, new Item.Properties()));

    /** How visible the server says this client's player is, in percent. Only used on the client. */
    public static int clientVisibility;

    static {
        BIOME_MODIFIERS.register("replace_spawns", () -> ReplaceSpawnsBiomeModifier.CODEC);
    }

    public ScaryZombiesMod(IEventBus modBus, ModContainer container) {
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        BIOME_MODIFIERS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, ScaryZombiesConfig.SPEC);

        modBus.addListener(EntityAttributeCreationEvent.class,
                event -> event.put(SCARY_ZOMBIE.get(), ScaryZombie.createAttributes().build()));
        modBus.addListener(RegisterSpawnPlacementsEvent.class,
                event -> event.register(SCARY_ZOMBIE.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE));
        modBus.addListener(RegisterDataMapTypesEvent.class, event -> event.register(Noise.LOUDNESS));
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                event.accept(SPAWN_EGG);
            }
        });
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("1")
                .playToClient(VisibilityPayload.TYPE, VisibilityPayload.CODEC,
                        (payload, context) -> context.enqueueWork(() -> clientVisibility = payload.percent())));
        NeoForge.EVENT_BUS.addListener(Noise::onGameEvent);
        NeoForge.EVENT_BUS.addListener(VisibilityPayload::onPlayerTick);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
