package net.scaryzombies;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

/**
 * Swaps one mob for another in every biome's natural spawns, keeping that biome's weight and group size.
 * NeoForge's add_spawns and remove_spawns cannot do this: they need one fixed weight for all biomes.
 */
public record ReplaceSpawnsBiomeModifier(EntityType<?> replace, EntityType<?> with) implements BiomeModifier {
    public static final MapCodec<ReplaceSpawnsBiomeModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("replace").forGetter(ReplaceSpawnsBiomeModifier::replace),
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("with").forGetter(ReplaceSpawnsBiomeModifier::with)
    ).apply(instance, ReplaceSpawnsBiomeModifier::new));

    @Override
    public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase == Phase.AFTER_EVERYTHING) {
            WeightedList.Builder<SpawnerData> spawner = builder.getMobSpawnSettings().getSpawner(replace.getCategory());
            if (spawner == null) {
                return;
            }
            List<Weighted<SpawnerData>> swapped = new ArrayList<>();
            for (Weighted<SpawnerData> spawn : spawner.getList()) {
                swapped.add(spawn.value().type() == replace ? spawn.map(data -> new SpawnerData(with, data.count())) : spawn);
            }
            spawner.removeIf(spawn -> true);
            spawner.addAll(swapped);
        }
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
