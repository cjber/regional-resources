package dev.cjber.regionalresources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParseException;
import dev.cjber.regionalresources.config.ConfigLoader;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigTest {
  @Test
  void defaultsRoundTripThroughJson() {
    RegionalConfig defaults = RegionalConfig.defaults();
    RegionalConfig parsed = ConfigLoader.parse(ConfigLoader.toJson(defaults));
    assertEquals(defaults.regionChunks, parsed.regionChunks);
    assertEquals(defaults.salt, parsed.salt);
    assertEquals(defaults.emptyWeight, parsed.emptyWeight);
    assertEquals(defaults.resources.size(), parsed.resources.size());
    for (int i = 0; i < defaults.resources.size(); i++) {
      ResourceConfig expected = defaults.resources.get(i);
      ResourceConfig actual = parsed.resources.get(i);
      assertEquals(expected.id, actual.id);
      assertEquals(expected.type, actual.type);
      assertEquals(expected.block, actual.block);
      assertEquals(expected.deepslateBlock, actual.deepslateBlock);
      assertEquals(expected.weight, actual.weight);
      assertEquals(expected.minY, actual.minY);
      assertEquals(expected.maxY, actual.maxY);
      assertEquals(expected.clusterSize, actual.clusterSize);
      assertEquals(expected.clustersPerChunk, actual.clustersPerChunk);
      assertEquals(expected.replace, actual.replace);
      assertEquals(expected.biomes, actual.biomes);
      assertEquals(expected.surfaceBiome, actual.surfaceBiome);
    }
  }

  @Test
  void defaultsCoverOresAndWildCrops() {
    RegionalConfig defaults = RegionalConfig.defaults();
    assertTrue(defaults.resources.stream().anyMatch(ResourceConfig::isOre));
    assertTrue(defaults.resources.stream().anyMatch(ResourceConfig::isCrop));
    assertTrue(defaults.resources.stream().anyMatch(r -> r.id.equals("pumpkin") && r.isCrop()));
    assertTrue(defaults.resources.stream().anyMatch(r -> r.id.equals("melon") && r.isCrop()));
    assertTrue(
        defaults.resources.stream()
            .anyMatch(r ->
                r.id.equals("sweet_berry")
                    && r.isCrop()
                    && r.block.equals("minecraft:sweet_berry_bush")
                    && r.replace.contains("minecraft:patch_berry_common")
                    && r.replace.contains("minecraft:patch_berry_rare")));
    for (String ore :
        List.of("iron", "copper", "coal", "gold", "diamond", "redstone", "lapis", "emerald")) {
      assertTrue(
          defaults.resources.stream().anyMatch(r -> r.id.equals(ore) && r.isOre()),
          "default config includes " + ore);
    }
    assertTrue(defaults.resources.stream().anyMatch(r -> r.id.equals("iron") && r.isOre()));
  }

  @Test
  void normalizeClampsAndDropsBadResources() {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 0;
    config.emptyWeight = -4;
    ResourceConfig good = resource("gold", "ore", "minecraft:gold_ore");
    good.minY = 20;
    good.maxY = 10;
    good.weight = -1;
    good.clusterSize = 9999;
    good.clustersPerChunk = 0;
    good.biomes = List.of("#minecraft:is_overworld", "not a biome", "minecraft:plains");
    good.replace = List.of("minecraft:ore_gold", "bad");
    ResourceConfig badType = resource("bad", "tree", "minecraft:oak_log");
    ResourceConfig badBlock = resource("badblock", "ore", "minecraft:stone");
    badBlock.block = "minecraft:not valid";
    ResourceConfig duplicate = resource("gold", "ore", "minecraft:iron_ore");
    config.resources = List.of(good, badType, badBlock, duplicate);

    config.normalize();

    assertEquals(1, config.regionChunks);
    assertEquals(0.0, config.emptyWeight);
    assertEquals(1, config.resources.size());
    ResourceConfig kept = config.resources.get(0);
    assertEquals(10, kept.minY);
    assertEquals(20, kept.maxY);
    assertEquals(1.0, kept.weight);
    assertEquals(256, kept.clusterSize);
    assertEquals(1, kept.clustersPerChunk);
    assertEquals(List.of("minecraft:ore_gold"), kept.replace);
    assertEquals(List.of("#minecraft:is_overworld", "minecraft:plains"), kept.biomes);
  }

  @Test
  void invalidBiomeFiltersDoNotWidenToAllBiomes() {
    RegionalConfig config = new RegionalConfig();
    ResourceConfig resource = resource("gold", "ore", "minecraft:gold_ore");
    resource.biomes = List.of("bad biome", "#bad");
    config.resources = List.of(resource);
    config.normalize();
    assertEquals(1, config.resources.size());
    assertEquals(List.of(""), config.resources.get(0).biomes);
  }

  @Test
  void surfaceBiomeDefaultsTrueAndParsesFalse() {
    ResourceConfig defaults = RegionalConfig.defaults().resources.get(0);
    assertTrue(defaults.surfaceBiome);
    RegionalConfig config =
        ConfigLoader.parse(
            "{\"resources\": [{\"id\": \"gold\", \"type\": \"ore\", \"block\": \"minecraft:gold_ore\", \"biomes\": [\"minecraft:plains\"], \"surfaceBiome\": false}]}");
    assertFalse(config.resources.get(0).surfaceBiome);
    RegionalConfig omitted =
        ConfigLoader.parse(
            "{\"resources\": [{\"id\": \"gold\", \"type\": \"ore\", \"block\": \"minecraft:gold_ore\"}]}");
    assertTrue(omitted.resources.get(0).surfaceBiome);
  }

  @Test
  void rejectsEmptyJson() {
    assertThrows(JsonParseException.class, () -> ConfigLoader.parse("null"));
  }

  @Test
  void parseAcceptsPartialJsonWithDefaults() {
    RegionalConfig config = ConfigLoader.parse("{\"regionChunks\": 4, \"salt\": 9}");
    assertEquals(4, config.regionChunks);
    assertEquals(9, config.salt);
    assertFalse(config.resources == null);
    assertTrue(config.resources.isEmpty());
  }

  private static ResourceConfig resource(String id, String type, String block) {
    ResourceConfig resource = new ResourceConfig();
    resource.id = id;
    resource.type = type;
    resource.block = block;
    return resource;
  }
}
