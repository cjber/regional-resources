package dev.cjber.regionalresources.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.ConfigLoader;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.item.ProspectorsCompassItem;
import dev.cjber.regionalresources.world.RegionMath;
import dev.cjber.regionalresources.world.RegionSearch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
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
      checkDeepslateVariant(level, base + 300);
      checkEmptyRegion(level, base + 400);
      checkBiomeFilter(level, base + 500);
      checkSweetBerryCrop(level, base + 600);
      checkMultipleClusters(level, base + 700);
      checkCommands(level);
      checkReload(level);
    } catch (AssertionError error) {
      RegionalResources.replaceConfig(previous);
      helper.fail(String.valueOf(error.getMessage()));
      return;
    } catch (RuntimeException error) {
      RegionalResources.replaceConfig(previous);
      helper.fail(String.valueOf(error.getMessage()));
      return;
    }
    RegionalResources.replaceConfig(previous);
    helper.succeed();
  }

  @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 600)
  public void netherRegionsAndCompass(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    RegionalConfig previous = RegionalResources.config();
    try {
      int base = 5000 + (int) ((System.nanoTime() / 1_000_000L) % 1_000_000L);
      checkNetherResourceStaysInTheNether(level, base);
      checkOverworldMapIgnoresNetherResources(level);
      checkFindRadiusCap(level);
      checkFindRefusesOtherDimension(level);
      checkCompass(helper, level);
    } catch (AssertionError | RuntimeException error) {
      RegionalResources.replaceConfig(previous);
      helper.fail(String.valueOf(error.getMessage()));
      return;
    }
    RegionalResources.replaceConfig(previous);
    helper.succeed();
  }

  private static ResourceConfig netherOre(String id, String block, int clusterSize) {
    ResourceConfig resource = ore(id, block, clusterSize);
    resource.dimension = ResourceConfig.NETHER;
    resource.minY = 40;
    resource.maxY = 42;
    return resource;
  }

  private static void checkNetherResourceStaysInTheNether(ServerLevel overworld, int base) {
    ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
    require(nether != null, "the Nether is loaded");
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 71L;
    config.emptyWeight = 0.0;
    config.resources = List.of(netherOre("glow", "minecraft:gold_block", 6));
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    nether.getChunk(chunk.x, chunk.z);
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        for (int y = 40; y <= 42; y++) {
          nether.setBlock(
              new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z),
              Blocks.NETHERRACK.defaultBlockState(),
              2);
        }
      }
    }
    placeFeature(nether, RegionalResources.REGIONAL_ORE_KEY, chunk);
    int placed = 0;
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        for (int y = 40; y <= 42; y++) {
          if (nether
              .getBlockState(new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z))
              .is(Blocks.GOLD_BLOCK)) {
            placed++;
          }
        }
      }
    }
    require(
        placed == 6, "a Nether resource fills 6 netherrack blocks in the Nether, found " + placed);

    ChunkPos overworldChunk = new ChunkPos(base, base + 10);
    fillStone(overworld, overworldChunk);
    boolean leaked = tryPlaceFeature(overworld, RegionalResources.REGIONAL_ORE_KEY, overworldChunk);
    require(!leaked, "a Nether resource places nothing in the Overworld");
  }

  private static void checkOverworldMapIgnoresNetherResources(ServerLevel level) {
    RegionalConfig overworldOnly = new RegionalConfig();
    overworldOnly.salt = 99L;
    overworldOnly.resources =
        new ArrayList<>(
            List.of(
                ore("gold", "minecraft:gold_block", 4), ore("iron", "minecraft:iron_block", 4)));
    overworldOnly.normalize();
    RegionalConfig withNether = new RegionalConfig();
    withNether.salt = 99L;
    withNether.resources =
        new ArrayList<>(
            List.of(
                ore("gold", "minecraft:gold_block", 4),
                netherOre("quartz", "minecraft:quartz_block", 4),
                ore("iron", "minecraft:iron_block", 4)));
    withNether.normalize();
    List<RegionMath.WeightedResource> before =
        RegionalResources.weightedResources(overworldOnly, ResourceConfig.OVERWORLD);
    List<RegionMath.WeightedResource> after =
        RegionalResources.weightedResources(withNether, ResourceConfig.OVERWORLD);
    for (int x = -20; x <= 20; x++) {
      for (int z = -20; z <= 20; z++) {
        int a =
            RegionMath.selectResource(
                level.getSeed(), 99L, x, z, before, overworldOnly.emptyWeight);
        int b =
            RegionMath.selectResource(level.getSeed(), 99L, x, z, after, withNether.emptyWeight);
        String expected = a < 0 ? "empty" : overworldOnly.resources.get(a).id;
        String actual = b < 0 ? "empty" : withNether.resources.get(b).id;
        require(
            expected.equals(actual),
            "region " + x + "," + z + " keeps " + expected + " after adding a Nether resource");
      }
    }
  }

  private static void checkFindRadiusCap(ServerLevel level) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 8;
    config.salt = 61L;
    config.emptyWeight = 0.0;
    config.maxFindRadius = 4;
    config.resources = List.of(ore("gold", "minecraft:gold_block", 4));
    config.normalize();
    RegionalResources.replaceConfig(config);
    require(runCommand(level, "regional_resources find gold 4") == 1, "find within the cap runs");
    require(
        runCommand(level, "regional_resources find gold 5") == 0, "find above the cap is refused");
    require(
        runCommand(level, "regional_resources find gold") == 1,
        "find without a radius stays inside the cap");
  }

  private static void checkFindRefusesOtherDimension(ServerLevel level) {
    RegionalConfig config = new RegionalConfig();
    config.salt = 62L;
    config.emptyWeight = 0.0;
    config.resources = List.of(netherOre("quartz", "minecraft:quartz_block", 4));
    config.normalize();
    RegionalResources.replaceConfig(config);
    require(
        runCommand(level, "regional_resources find quartz") == 0,
        "find refuses a Nether resource from the Overworld");
  }

  @SuppressWarnings("removal") // the only server-side mock player in this GameTest API
  private static void checkCompass(GameTestHelper helper, ServerLevel level) {
    RegionalConfig config = new RegionalConfig();
    config.salt = 63L;
    config.emptyWeight = 0.0;
    config.resources =
        new ArrayList<>(
            List.of(
                ore("gold", "minecraft:gold_block", 4),
                netherOre("quartz", "minecraft:quartz_block", 4),
                ore("iron", "minecraft:iron_block", 4)));
    config.normalize();
    RegionalResources.replaceConfig(config);
    List<ResourceConfig> available = RegionSearch.resourcesIn(config, level);
    require(
        available.size() == 2,
        "the compass lists only Overworld resources, found " + available.size());
    require(
        ProspectorsCompassItem.next(available, "").id.equals("gold"),
        "an untuned compass picks the first resource");
    require(
        ProspectorsCompassItem.next(available, "gold").id.equals("iron"),
        "tuning moves to the next resource");
    require(ProspectorsCompassItem.next(available, "iron").id.equals("gold"), "tuning wraps round");

    ServerPlayer player = helper.makeMockServerPlayerInLevel();
    ItemStack stack = new ItemStack(RegionalResources.PROSPECTORS_COMPASS);
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    require(ProspectorsCompassItem.target(stack).isEmpty(), "a new compass is untuned");
    stack.use(level, player, InteractionHand.MAIN_HAND);
    require(ProspectorsCompassItem.target(stack).equals("gold"), "the first use tunes to gold");
    stack.use(level, player, InteractionHand.MAIN_HAND);
    require(
        ProspectorsCompassItem.target(stack).equals("gold"),
        "using a tuned compass reads it and keeps the target");
    player.setShiftKeyDown(true);
    stack.use(level, player, InteractionHand.MAIN_HAND);
    require(
        ProspectorsCompassItem.target(stack).equals("iron"),
        "sneak-use tunes to the next resource");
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
    PlacedFeature vanillaPumpkin =
        registry.get(
            ResourceKey.create(
                Registries.PLACED_FEATURE,
                ResourceLocation.fromNamespaceAndPath("minecraft", "patch_pumpkin")));
    require(
        vanillaPumpkin == null || !settings.hasFeature(vanillaPumpkin),
        "default config removes vanilla patch_pumpkin from plains");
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
    List<RegionMath.WeightedResource> weights =
        RegionalResources.weightedResources(config, ResourceConfig.OVERWORLD);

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

  private static void checkDeepslateVariant(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 13L;
    config.emptyWeight = 0.0;
    ResourceConfig gold = ore("gold", "minecraft:gold_block", 8);
    gold.deepslateBlock = "minecraft:diamond_block";
    config.resources = List.of(gold);
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    level.getChunk(chunk.x, chunk.z);
    fillChunk(level, chunk, Blocks.DEEPSLATE.defaultBlockState());
    placeFeature(level, RegionalResources.REGIONAL_ORE_KEY, chunk);
    int deepslatePlaced = countInChunk(level, chunk, Blocks.DIAMOND_BLOCK);
    int stonePlaced = countInChunk(level, chunk, Blocks.GOLD_BLOCK);
    require(
        deepslatePlaced == 8,
        "deepslate variant places 8 diamond blocks, found " + deepslatePlaced);
    require(stonePlaced == 0, "deepslate chunk places no stone variant, found " + stonePlaced);
  }

  private static void checkEmptyRegion(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 21L;
    config.emptyWeight = 1.0;
    config.resources = List.of(ore("gold", "minecraft:gold_block", 4));
    config.normalize();
    RegionalResources.replaceConfig(config);
    List<RegionMath.WeightedResource> weights =
        RegionalResources.weightedResources(config, ResourceConfig.OVERWORLD);
    ChunkPos emptyChunk = null;
    for (int i = 0; i < 64 && emptyChunk == null; i++) {
      int chunkX = base + i;
      int chunkZ = base;
      if (RegionMath.selectResource(
              level.getSeed(), config.salt, chunkX, chunkZ, weights, config.emptyWeight)
          == -1) {
        emptyChunk = new ChunkPos(chunkX, chunkZ);
      }
    }
    require(emptyChunk != null, "an empty region is selected for the test");
    fillStone(level, emptyChunk);
    boolean placed = tryPlaceFeature(level, RegionalResources.REGIONAL_ORE_KEY, emptyChunk);
    require(!placed, "empty region places no ore feature");
    require(
        countInChunk(level, emptyChunk, Blocks.GOLD_BLOCK) == 0,
        "empty region places no gold blocks");
  }

  private static void checkBiomeFilter(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 31L;
    config.emptyWeight = 0.0;
    ResourceConfig gold = ore("gold", "minecraft:gold_block", 4);
    gold.biomes = List.of("#minecraft:is_nether");
    config.resources = List.of(gold);
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    fillStone(level, chunk);
    boolean blocked = tryPlaceFeature(level, RegionalResources.REGIONAL_ORE_KEY, chunk);
    require(!blocked, "ore with a non-matching biome tag places nothing in the Overworld");
    require(
        countInChunk(level, chunk, Blocks.GOLD_BLOCK) == 0,
        "blocked biome filter places no gold blocks");
    gold.biomes = List.of("#minecraft:is_overworld");
    config.normalize();
    RegionalResources.replaceConfig(config);
    fillStone(level, chunk);
    placeFeature(level, RegionalResources.REGIONAL_ORE_KEY, chunk);
    require(
        countInChunk(level, chunk, Blocks.GOLD_BLOCK) == 4,
        "matching biome tag places 4 gold blocks");
  }

  private static void checkSweetBerryCrop(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 41L;
    config.emptyWeight = 0.0;
    ResourceConfig berry = new ResourceConfig();
    berry.id = "sweet_berry";
    berry.type = "crop";
    berry.block = "minecraft:sweet_berry_bush";
    berry.weight = 1.0;
    berry.clusterSize = 8;
    berry.clustersPerChunk = 1;
    config.resources = List.of(berry);
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    level.getChunk(chunk.x, chunk.z);
    placeFeature(level, RegionalResources.REGIONAL_CROP_KEY, chunk);
    int count = countInChunk(level, chunk, Blocks.SWEET_BERRY_BUSH);
    require(
        count > 0 && count <= 8, "sweet berry patch places between 1 and 8 bushes, found " + count);
    BlockPos found = findInChunk(level, chunk, Blocks.SWEET_BERRY_BUSH);
    require(found != null, "sweet berry bush is present");
    BlockState state = level.getBlockState(found);
    require(
        state.getValue(SweetBerryBushBlock.AGE) == 3, "sweet berry bushes are placed fully grown");
    BlockState ground = level.getBlockState(found.below());
    require(
        ground.is(BlockTags.DIRT) || ground.is(Blocks.FARMLAND),
        "sweet berry bushes sit on dirt or farmland");
  }

  private static void checkMultipleClusters(ServerLevel level, int base) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 1;
    config.salt = 51L;
    config.emptyWeight = 0.0;
    ResourceConfig gold = ore("gold", "minecraft:gold_block", 1);
    gold.clustersPerChunk = 4;
    config.resources = List.of(gold);
    config.normalize();
    RegionalResources.replaceConfig(config);
    ChunkPos chunk = new ChunkPos(base, base);
    fillStone(level, chunk);
    placeFeature(level, RegionalResources.REGIONAL_ORE_KEY, chunk);
    int goldBlocks = countInChunk(level, chunk, Blocks.GOLD_BLOCK);
    require(
        goldBlocks > 1 && goldBlocks <= 4,
        "clustersPerChunk 4 places between 2 and 4 single-block veins, found " + goldBlocks);
  }

  private static void checkCommands(ServerLevel level) {
    RegionalConfig config = new RegionalConfig();
    config.regionChunks = 8;
    config.salt = 61L;
    config.emptyWeight = 0.0;
    config.resources = List.of(ore("gold", "minecraft:gold_block", 4));
    config.normalize();
    RegionalResources.replaceConfig(config);
    int info = runCommand(level, "regional_resources info");
    require(info == 1, "regional_resources info runs");
    int find = runCommand(level, "regional_resources find gold");
    require(find == 1, "regional_resources find reports a configured resource");
    int missing = runCommand(level, "regional_resources find nope");
    require(missing == 0, "regional_resources find rejects an unknown resource");
  }

  private static int runCommand(ServerLevel level, String command) {
    try {
      return level
          .getServer()
          .getCommands()
          .getDispatcher()
          .execute(command, level.getServer().createCommandSourceStack());
    } catch (CommandSyntaxException error) {
      throw new AssertionError(error);
    }
  }

  private static void checkReload(ServerLevel level) {
    Path path = FabricLoader.getInstance().getConfigDir().resolve(ConfigLoader.FILE_NAME);
    RegionalConfig previous = RegionalResources.config();
    String original = null;
    try {
      if (Files.exists(path)) {
        original = Files.readString(path);
      }
      RegionalConfig next = new RegionalConfig();
      next.regionChunks = 4;
      next.salt = 1234L;
      next.emptyWeight = 0.0;
      next.resources = new ArrayList<>(List.of(ore("gold", "minecraft:gold_block", 4)));
      next.normalize();
      if (path.getParent() != null) {
        Files.createDirectories(path.getParent());
      }
      Files.writeString(path, ConfigLoader.toJson(next));
      int result = runCommand(level, "regional_resources reload");
      require(result == 1, "regional_resources reload succeeds with a valid config");
      require(
          RegionalResources.config().salt == 1234L,
          "regional_resources reload applies the new salt");
      require(
          RegionalResources.config().resources.size() == 1,
          "regional_resources reload applies the new resource list");
    } catch (IOException error) {
      throw new RuntimeException(error);
    } finally {
      try {
        if (original == null) {
          Files.deleteIfExists(path);
        } else {
          Files.writeString(path, original);
        }
      } catch (IOException error) {
        throw new RuntimeException(error);
      }
      RegionalResources.replaceConfig(previous);
    }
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
    require(
        tryPlaceFeature(level, key, chunk),
        "placed feature " + key.location() + " placed blocks in " + chunk);
  }

  private static boolean tryPlaceFeature(
      ServerLevel level, ResourceKey<PlacedFeature> key, ChunkPos chunk) {
    PlacedFeature feature =
        level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).get(key);
    require(feature != null, "placed feature " + key.location() + " is registered");
    BlockPos origin = new BlockPos(chunk.getMinBlockX(), 0, chunk.getMinBlockZ());
    return feature.place(
        level, level.getChunkSource().getGenerator(), RandomSource.create(1L), origin);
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
    fillChunk(level, chunk, Blocks.STONE.defaultBlockState());
  }

  private static void fillChunk(ServerLevel level, ChunkPos chunk, BlockState state) {
    level.getChunk(chunk.x, chunk.z);
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 16; z++) {
        for (int y = -63; y <= -61; y++) {
          level.setBlock(
              new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z), state, 2);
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
