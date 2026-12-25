package net.scaryzombies;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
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
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase == Phase.AFTER_EVERYTHING) {
            builder.getMobSpawnSettings().getSpawner(replace.getCategory()).replaceAll(
                    spawn -> spawn.type == replace ? new SpawnerData(with, spawn.getWeight(), spawn.minCount, spawn.maxCount) : spawn);
        }
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
