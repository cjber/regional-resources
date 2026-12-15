package dev.cjber.regionalresources.gametest;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionMath;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public final class RegionalGameTest implements FabricGameTest {
  @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 600)
  public void regionalOreAndCropSpawning(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    RegionalConfig previous = RegionalResources.config();
    try {
      int base = 1000 + (int) ((System.nanoTime() / 1_000_000L) % 1_000_000L);
      checkWorldgenRegistered(level);
      checkOreLocking(level, base);
      checkClusterSize(level, base + 100);
      checkCrops(level, base + 200);
    } catch (AssertionError error) {
      RegionalResources.replaceConfig(previous);
      helper.fail(String.valueOf(error.getMessage()));
      return;
    }
    RegionalResources.replaceConfig(previous);
    helper.succeed();
  }

  private static void checkWorldgenRegistered(ServerLevel level) {
    var registry = level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
    PlacedFeature regionalOre = registry.get(RegionalResources.REGIONAL_ORE_KEY);
    PlacedFeature regionalCrop = registry.get(RegionalResources.REGIONAL_CROP_KEY);
    require(regionalOre != null, "regional ore placed feature is registered");
    require(regionalCrop != null, "regional crop placed feature is registered");
    var configured =
        level
            .registryAccess()
            .registryOrThrow(Registries.CONFIGURED_FEATURE)
            .get(
                ResourceKey.create(
                    Registries.CONFIGURED_FEATURE,
                    ResourceLocation.fromNamespaceAndPath(
                        RegionalResources.MOD_ID, "regional_ore")));
    require(configured != null, "regional ore configured feature is registered");
    var biome = level.getBiome(new BlockPos(0, 64, 0));
    var settings = biome.value().getGenerationSettings();
    require(settings.hasFeature(regionalOre), "plains biome has the regional ore feature");
    require(settings.hasFeature(regionalCrop), "plains biome has the regional crop feature");
    PlacedFeature vanillaIron =
        registry.get(
            ResourceKey.create(
                Registries.PLACED_FEATURE,
                ResourceLocation.fromNamespaceAndPath("minecraft", "ore_iron_small")));
    require(
        vanillaIron == null || !settings.hasFeature(vanillaIron),
        "default config removes vanilla ore_iron_small from plains");
  }

  private static void checkOreLocking(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 2;
    config.salt = 77L;
    config.emptyWeight = 0.0;
    ResourceConfig gold = ore("gold", "minecraft:gold_block", 4);
    ResourceConfig diamond = ore("diamond", "minecraft:diamond_block", 4);
    config.resources = List.of(gold, diamond);
    config.normalize();
    RegionalResources.replaceConfig(config);
    List<RegionMath.WeightedResource> weights = RegionalResources.weightedResources(config);

    int regionBase = base / 4;
    RegionMath.RegionKey goldRegion = null;
    RegionMath.RegionKey diamondRegion = null;
    for (int x = regionBase;
        x < regionBase + 80 && (goldRegion == null || diamondRegion == null);
        x++) {
      int selected =
          RegionMath.selectResource(
              level.getSeed(), config.salt, x, regionBase, weights, config.emptyWeight);
      if (selected == 0 && goldRegion == null) {
        goldRegion = new RegionMath.RegionKey(x, regionBase);
      } else if (selected == 1 && diamondRegion == null) {
        diamondRegion = new RegionMath.RegionKey(x, regionBase);
      }
    }
    require(goldRegion != null, "a region is assigned gold");
    require(diamondRegion != null, "a region is assigned diamond");

    checkLockedRegion(
        level, goldRegion, config.regionChunks, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK);
    checkLockedRegion(
        level, diamondRegion, config.regionChunks, Blocks.DIAMOND_BLOCK, Blocks.GOLD_BLOCK);
  }

  private static void checkLockedRegion(
      ServerLevel level,
      RegionMath.RegionKey region,
      int regionChunks,
      net.minecraft.world.level.block.Block expected,
      net.minecraft.world.level.block.Block forbidden) {
    int chunkX = region.x() * regionChunks;
    int chunkZ = region.z() * regionChunks;
    checkOreChunk(level, new ChunkPos(chunkX, chunkZ), expected, forbidden, 4);
    checkOreChunk(
        level,
        new ChunkPos(chunkX + regionChunks - 1, chunkZ + regionChunks - 1),
        expected,
        forbidden,
        4);
  }

  private static void checkClusterSize(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 2;
    config.salt = 5L;
    config.emptyWeight = 0.0;
    config.resources = List.of(ore("gold", "minecraft:gold_block", 8));
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    fillStone(level, chunk);
    placeFeature(level, RegionalResources.REGIONAL_ORE_KEY, chunk);
    int gold = countInChunk(level, chunk, Blocks.GOLD_BLOCK);
    require(gold == 8, "clusterSize 8 places 8 gold blocks, found " + gold);
  }

  private static void checkCrops(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 3L;
    config.emptyWeight = 0.0;
    ResourceConfig pumpkin = new ResourceConfig();
    pumpkin.id = "pumpkin";
    pumpkin.type = "crop";
    pumpkin.block = "minecraft:pumpkin";
    pumpkin.weight = 1.0;
    pumpkin.clusterSize = 8;
    pumpkin.clustersPerChunk = 1;
    config.resources = List.of(pumpkin);
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    level.getChunk(chunk.x, chunk.z);
    placeFeature(level, RegionalResources.REGIONAL_CROP_KEY, chunk);
    int count = countInChunk(level, chunk, Blocks.PUMPKIN);
    require(count > 0 && count <= 8, "crop patch places between 1 and 8 pumpkins, found " + count);
    BlockPos found = findInChunk(level, chunk, Blocks.PUMPKIN);
    require(found != null, "pumpkin patch is present");
    BlockState ground = level.getBlockState(found.below());
    require(
        ground.is(BlockTags.DIRT) || ground.is(Blocks.FARMLAND),
        "pumpkins sit on dirt or farmland");
  }

  private static void checkOreChunk(
      ServerLevel level,
      ChunkPos chunk,
      net.minecraft.world.level.block.Block expected,
      net.minecraft.world.level.block.Block forbidden,
      int expectedCount) {
    fillStone(level, chunk);
    placeFeature(level, RegionalResources.REGIONAL_ORE_KEY, chunk);
    int expectedBlocks = countInChunk(level, chunk, expected);
    int forbiddenBlocks = countInChunk(level, chunk, forbidden);
    require(
        expectedBlocks == expectedCount,
        "chunk "
            + chunk.x
            + ","
            + chunk.z
            + " places "
            + expectedCount
            + " of expected block, found "
            + expectedBlocks);
    require(
        forbiddenBlocks == 0,
        "chunk " + chunk.x + "," + chunk.z + " has no other resource, found " + forbiddenBlocks);
  }

  private static void placeFeature(
      ServerLevel level, ResourceKey<PlacedFeature> key, ChunkPos chunk) {
    PlacedFeature feature =
        level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).get(key);
    require(feature != null, "placed feature " + key.location() + " is registered");
    BlockPos origin = new BlockPos(chunk.getMinBlockX(), 0, chunk.getMinBlockZ());
    boolean placed =
        feature.place(
            level, level.getChunkSource().getGenerator(), RandomSource.create(1L), origin);
    require(placed, "placed feature " + key.location() + " placed blocks in " + chunk);
  }

  private static ResourceConfig ore(String id, String block, int clusterSize) {
    ResourceConfig resource = new ResourceConfig();
    resource.id = id;
    resource.type = "ore";
    resource.block = block;
    resource.deepslateBlock = block;
    resource.weight = 1.0;
    resource.minY = -63;
    resource.maxY = -61;
    resource.clusterSize = clusterSize;
    resource.clustersPerChunk = 1;
    return resource;
  }

  private static void fillStone(ServerLevel level, ChunkPos chunk) {
    level.getChunk(chunk.x, chunk.z);
    BlockState stone = Blocks.STONE.defaultBlockState();
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        for (int y = -63; y <= -61; y++) {
          level.setBlock(
              new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z), stone, 2);
        }
      }
    }
  }

  private static int countInChunk(
      ServerLevel level, ChunkPos chunk, net.minecraft.world.level.block.Block block) {
    int count = 0;
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        for (int y = -64; y <= -50; y++) {
          if (level
              .getBlockState(new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z))
              .is(block)) {
            count++;
          }
        }
      }
    }
    return count;
  }

  private static BlockPos findInChunk(
      ServerLevel level, ChunkPos chunk, net.minecraft.world.level.block.Block block) {
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        for (int y = -64; y <= -50; y++) {
          BlockPos pos = new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z);
          if (level.getBlockState(pos).is(block)) {
            return pos;
          }
        }
      }
    }
    return null;
  }

  private static void require(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }
}
