package dev.cjber.regionalresources.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The config file model and its defaults. Kept free of Minecraft types so unit tests cover it. */
public final class RegionalConfig {
  private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+");
  private static final Pattern RESOURCE_LOCATION = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

  public int regionChunks = 8;
  public long salt = 0L;
  public double emptyWeight = 3.0;

  /** Largest radius, in regions, that find and the prospector's compass will search. */
  public int maxFindRadius = 256;

  public List<ResourceConfig> resources = new ArrayList<>();

  public static RegionalConfig defaults() {
    RegionalConfig config = new RegionalConfig();
    config.resources.add(
        ore(
            "iron",
            "minecraft:iron_ore",
            "minecraft:deepslate_iron_ore",
            4.0,
            -32,
            72,
            24,
            2,
            "minecraft:ore_iron_small",
            "minecraft:ore_iron_middle",
            "minecraft:ore_iron_upper"));
    config.resources.add(
        ore(
            "copper",
            "minecraft:copper_ore",
            "minecraft:deepslate_copper_ore",
            2.0,
            -16,
            112,
            20,
            2,
            "minecraft:ore_copper",
            "minecraft:ore_copper_large"));
    config.resources.add(
        ore(
            "coal",
            "minecraft:coal_ore",
            "minecraft:deepslate_coal_ore",
            2.0,
            0,
            128,
            24,
            2,
            "minecraft:ore_coal_lower",
            "minecraft:ore_coal_upper"));
    config.resources.add(
        ore(
            "gold",
            "minecraft:gold_ore",
            "minecraft:deepslate_gold_ore",
            1.0,
            -48,
            32,
            12,
            1,
            "minecraft:ore_gold",
            "minecraft:ore_gold_lower",
            "minecraft:ore_gold_extra"));
    config.resources.add(
        ore(
            "diamond",
            "minecraft:diamond_ore",
            "minecraft:deepslate_diamond_ore",
            1.0,
            -64,
            16,
            10,
            1,
            "minecraft:ore_diamond",
            "minecraft:ore_diamond_buried",
            "minecraft:ore_diamond_medium",
            "minecraft:ore_diamond_large"));
    config.resources.add(
        ore(
            "redstone",
            "minecraft:redstone_ore",
            "minecraft:deepslate_redstone_ore",
            1.0,
            -64,
            16,
            16,
            1,
            "minecraft:ore_redstone",
            "minecraft:ore_redstone_lower"));
    config.resources.add(
        ore(
            "lapis",
            "minecraft:lapis_ore",
            "minecraft:deepslate_lapis_ore",
            1.0,
            -32,
            32,
            14,
            1,
            "minecraft:ore_lapis",
            "minecraft:ore_lapis_buried"));
    config.resources.add(
        ore(
            "emerald",
            "minecraft:emerald_ore",
            "minecraft:deepslate_emerald_ore",
            1.0,
            -16,
            256,
            6,
            1,
            "minecraft:ore_emerald"));
    config.resources.add(
        nether(
            ore(
                "nether_quartz",
                "minecraft:nether_quartz_ore",
                "",
                4.0,
                10,
                117,
                14,
                2,
                "minecraft:ore_quartz_nether",
                "minecraft:ore_quartz_deltas")));
    config.resources.add(
        nether(
            ore(
                "nether_gold",
                "minecraft:nether_gold_ore",
                "",
                2.0,
                10,
                117,
                10,
                2,
                "minecraft:ore_gold_nether",
                "minecraft:ore_gold_deltas")));
    config.resources.add(
        nether(
            ore(
                "ancient_debris",
                "minecraft:ancient_debris",
                "",
                1.0,
                8,
                119,
                4,
                1,
                "minecraft:ore_debris_small",
                "minecraft:ore_ancient_debris_large")));
    config.resources.add(
        crop("pumpkin", "minecraft:pumpkin", 2.0, 16, 1, "minecraft:patch_pumpkin"));
    config.resources.add(
        crop(
            "melon",
            "minecraft:melon",
            2.0,
            12,
            1,
            "minecraft:patch_melon",
            "minecraft:patch_melon_sparse"));
    config.resources.add(
        crop(
            "sweet_berry",
            "minecraft:sweet_berry_bush",
            1.0,
            10,
            1,
            "minecraft:patch_berry_common",
            "minecraft:patch_berry_rare"));
    return config;
  }

  private static ResourceConfig ore(
      String id,
      String block,
      String deepslateBlock,
      double weight,
      int minY,
      int maxY,
      int clusterSize,
      int clustersPerChunk,
      String... replace) {
    ResourceConfig resource = new ResourceConfig();
    resource.id = id;
    resource.type = "ore";
    resource.block = block;
    resource.deepslateBlock = deepslateBlock;
    resource.weight = weight;
    resource.minY = minY;
    resource.maxY = maxY;
    resource.clusterSize = clusterSize;
    resource.clustersPerChunk = clustersPerChunk;
    resource.replace = new ArrayList<>(List.of(replace));
    return resource;
  }

  private static ResourceConfig nether(ResourceConfig resource) {
    resource.dimension = ResourceConfig.NETHER;
    return resource;
  }

  private static ResourceConfig crop(
      String id,
      String block,
      double weight,
      int clusterSize,
      int clustersPerChunk,
      String... replace) {
    ResourceConfig resource = new ResourceConfig();
    resource.id = id;
    resource.type = "crop";
    resource.block = block;
    resource.weight = weight;
    resource.clusterSize = clusterSize;
    resource.clustersPerChunk = clustersPerChunk;
    resource.replace = new ArrayList<>(List.of(replace));
    return resource;
  }

  /** Clamps numeric fields and drops resources that could never be placed safely. */
  public void normalize() {
    regionChunks = clamp(regionChunks, 1, 128);
    maxFindRadius = clamp(maxFindRadius, 1, 512);
    if (!Double.isFinite(emptyWeight) || emptyWeight < 0) {
      emptyWeight = 0;
    }
    if (resources == null) {
      resources = new ArrayList<>();
      return;
    }
    List<ResourceConfig> valid = new ArrayList<>();
    List<String> seen = new ArrayList<>();
    for (ResourceConfig resource : resources) {
      if (resource == null) {
        continue;
      }
      resource.type = resource.type == null ? "" : resource.type.trim().toLowerCase(Locale.ROOT);
      resource.id = resource.id == null ? "" : resource.id.toLowerCase(Locale.ROOT).trim();
      if (!ID.matcher(resource.id).matches()
          || seen.contains(resource.id)
          || !(resource.isOre() || resource.isCrop())) {
        continue;
      }
      if (!validLocation(resource.block)) {
        continue;
      }
      resource.dimension =
          resource.dimension == null || resource.dimension.isBlank()
              ? ResourceConfig.OVERWORLD
              : resource.dimension.trim();
      if (!ResourceConfig.OVERWORLD.equals(resource.dimension)
          && !ResourceConfig.NETHER.equals(resource.dimension)) {
        continue;
      }
      resource.block = resource.block.trim();
      if (resource.deepslateBlock == null) {
        resource.deepslateBlock = "";
      } else {
        resource.deepslateBlock = resource.deepslateBlock.trim();
        if (!resource.deepslateBlock.isEmpty() && !validLocation(resource.deepslateBlock)) {
          resource.deepslateBlock = "";
        }
      }
      if (!Double.isFinite(resource.weight) || resource.weight <= 0) {
        resource.weight = 1.0;
      }
      resource.minY = clamp(resource.minY, -2048, 2048);
      resource.maxY = clamp(resource.maxY, -2048, 2048);
      if (resource.minY > resource.maxY) {
        int swap = resource.minY;
        resource.minY = resource.maxY;
        resource.maxY = swap;
      }
      resource.clusterSize = clamp(resource.clusterSize, 1, 256);
      resource.clustersPerChunk = clamp(resource.clustersPerChunk, 1, 32);
      resource.replace = cleanLocations(resource.replace);
      resource.biomes = cleanBiomes(resource.biomes);
      seen.add(resource.id);
      valid.add(resource);
    }
    resources = valid;
  }

  private static int clamp(int value, int min, int max) {
    return Math.max(min, Math.min(max, value));
  }

  private static boolean validLocation(String value) {
    return value != null && RESOURCE_LOCATION.matcher(value.trim()).matches();
  }

  private static List<String> cleanLocations(List<String> values) {
    List<String> cleaned = new ArrayList<>();
    if (values == null) {
      return cleaned;
    }
    for (String value : values) {
      if (validLocation(value)) {
        cleaned.add(value.trim());
      }
    }
    return cleaned;
  }

  private static List<String> cleanBiomes(List<String> values) {
    List<String> cleaned = new ArrayList<>();
    if (values == null) {
      return cleaned;
    }
    boolean hadEntry = false;
    for (String value : values) {
      if (value == null || value.isBlank()) {
        continue;
      }
      hadEntry = true;
      String trimmed = value.trim();
      if (trimmed.startsWith("#")) {
        if (validLocation(trimmed.substring(1))) {
          cleaned.add(trimmed);
        }
      } else if (validLocation(trimmed)) {
        cleaned.add(trimmed);
      }
    }
    if (hadEntry && cleaned.isEmpty()) {
      // Keep the resource restricted to no biome instead of widening it to all biomes.
      cleaned.add("");
    }
    return cleaned;
  }
}
