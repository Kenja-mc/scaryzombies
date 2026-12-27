package net.scaryzombies;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

public record ReplaceSpawnsBiomeModifier(EntityType<?> replace, EntityType<?> with) implements BiomeModifier {
    public static final MapCodec<ReplaceSpawnsBiomeModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("replace").forGetter(ReplaceSpawnsBiomeModifier::replace),
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("with").forGetter(ReplaceSpawnsBiomeModifier::with)
    ).apply(instance, ReplaceSpawnsBiomeModifier::new));

    @Override
    public void modify(RegistryAccess registries, Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.AFTER_EVERYTHING) {
            return;
        }
        WeightedList.Builder<SpawnerData> spawner = builder.getMobSpawnSettings().getSpawner(replace.getCategory());
        if (spawner == null) {
            return;
        }
        spawner.getList().stream()
                .filter(spawn -> spawn.value().type() == replace)
                .toList()
                .forEach(spawn -> {
                    spawner.remove(spawn);
                    spawner.add(spawn.map(data -> new SpawnerData(with, data.count())));
                });
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
