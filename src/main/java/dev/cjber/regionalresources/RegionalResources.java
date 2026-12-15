package dev.cjber.regionalresources;

import dev.cjber.regionalresources.command.RegionalCommands;
import dev.cjber.regionalresources.config.ConfigLoader;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionMath;
import dev.cjber.regionalresources.world.RegionalFeature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModificationContext;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RegionalResources implements ModInitializer {
  public static final String MOD_ID = "regionalresources";
  public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

  public static final ResourceKey<PlacedFeature> REGIONAL_ORE_KEY =
      ResourceKey.create(Registries.PLACED_FEATURE, id("regional_ore"));
  public static final ResourceKey<PlacedFeature> REGIONAL_CROP_KEY =
      ResourceKey.create(Registries.PLACED_FEATURE, id("regional_crop"));

  public static final Feature<NoneFeatureConfiguration> REGIONAL_ORE_FEATURE =
      new RegionalFeature(RegionalFeature.Kind.ORE);
  public static final Feature<NoneFeatureConfiguration> REGIONAL_CROP_FEATURE =
      new RegionalFeature(RegionalFeature.Kind.CROP);

  private static final AtomicReference<RegionalConfig> CONFIG =
      new AtomicReference<>(RegionalConfig.defaults());

  public static RegionalConfig config() {
    return CONFIG.get();
  }

  public static void replaceConfig(RegionalConfig config) {
    CONFIG.set(config);
  }

  public static List<RegionMath.WeightedResource> weightedResources(RegionalConfig config) {
    List<RegionMath.WeightedResource> weights = new ArrayList<>();
    for (ResourceConfig resource : config.resources) {
      weights.add(new RegionMath.WeightedResource(resource.id, resource.weight));
    }
    return weights;
  }

  public static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
  }

  @Override
  public void onInitialize() {
    CONFIG.set(loadOrCreateConfig());
    Registry.register(BuiltInRegistries.FEATURE, id("regional_ore"), REGIONAL_ORE_FEATURE);
    Registry.register(BuiltInRegistries.FEATURE, id("regional_crop"), REGIONAL_CROP_FEATURE);
    registerBiomeModifications();
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> RegionalCommands.register(dispatcher));
  }

  private static void registerBiomeModifications() {
    BiomeModifications.create(id("worldgen"))
        .add(
            ModificationPhase.REMOVALS,
            BiomeSelectors.foundInOverworld(),
            context -> removeReplacedFeatures(context))
        .add(
            ModificationPhase.ADDITIONS,
            BiomeSelectors.foundInOverworld(),
            context -> {
              context
                  .getGenerationSettings()
                  .addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, REGIONAL_ORE_KEY);
              context
                  .getGenerationSettings()
                  .addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, REGIONAL_CROP_KEY);
            });
  }

  private static void removeReplacedFeatures(BiomeModificationContext context) {
    for (ResourceConfig resource : config().resources) {
      for (String replaced : resource.replace) {
        ResourceLocation location = ResourceLocation.tryParse(replaced);
        if (location != null) {
          context
              .getGenerationSettings()
              .removeFeature(ResourceKey.create(Registries.PLACED_FEATURE, location));
        }
      }
    }
  }

  public static RegionalConfig loadOrCreateConfig() {
    Path path = FabricLoader.getInstance().getConfigDir().resolve(ConfigLoader.FILE_NAME);
    if (Files.exists(path)) {
      try {
        return ConfigLoader.parse(Files.readString(path));
      } catch (Exception exception) {
        LOGGER.error("Could not read {}; using built-in defaults", path, exception);
        return RegionalConfig.defaults();
      }
    }
    RegionalConfig defaults = RegionalConfig.defaults();
    try {
      if (path.getParent() != null) {
        Files.createDirectories(path.getParent());
      }
      Files.writeString(path, ConfigLoader.toJson(defaults));
    } catch (IOException exception) {
      LOGGER.warn("Could not write default config {}", path, exception);
    }
    return defaults;
  }

  public static boolean reloadConfig() {
    Path path = FabricLoader.getInstance().getConfigDir().resolve(ConfigLoader.FILE_NAME);
    try {
      RegionalConfig loaded = ConfigLoader.parse(Files.readString(path));
      CONFIG.set(loaded);
      LOGGER.info("Reloaded {} with {} regional resources", path, loaded.resources.size());
      return true;
    } catch (Exception exception) {
      LOGGER.error("Could not reload {}", path, exception);
      return false;
    }
  }
}
