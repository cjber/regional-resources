package dev.cjber.regionalresources.world;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Places the one resource locked to the current chunk's region. */
public final class RegionalFeature extends Feature<NoneFeatureConfiguration> {
  public enum Kind {
    ORE,
    CROP
  }

  private static final Set<String> WARNED_BLOCKS = ConcurrentHashMap.newKeySet();

  private final Kind kind;

  public RegionalFeature(Kind kind) {
    super(NoneFeatureConfiguration.CODEC);
    this.kind = kind;
  }

  @Override
  public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
    return placeChunk(context.level(), ChunkPos.containing(context.origin()));
  }

  private boolean placeChunk(WorldGenLevel level, ChunkPos chunk) {
    RegionalConfig config = RegionalResources.config();
    RegionMath.RegionKey region =
        RegionMath.regionOf(
            Math.floorDiv(chunk.getMinBlockX(), 16),
            Math.floorDiv(chunk.getMinBlockZ(), 16),
            config.regionChunks);
    int selected =
        RegionMath.selectResource(
            level.getSeed(),
            config.salt,
            region.x(),
            region.z(),
            RegionalResources.weightedResources(config),
            config.emptyWeight);
    if (selected < 0 || selected >= config.resources.size()) {
      return false;
    }
    ResourceConfig resource = config.resources.get(selected);
    if ((kind == Kind.ORE && !resource.isOre()) || (kind == Kind.CROP && !resource.isCrop())) {
      return false;
    }
    if (kind == Kind.CROP
        && !biomeAllowsAt(
            level, new BlockPos(chunk.getMinBlockX(), 0, chunk.getMinBlockZ()), resource)) {
      return false;
    }
    BlockState state = resolveState(resource.block, false);
    if (state == null) {
      return false;
    }
    if (kind == Kind.ORE) {
      BlockState deepslateState = resolveState(resource.deepslateBlock, true);
      return placeOre(
          level,
          chunk,
          resource,
          state,
          deepslateState == null ? state : deepslateState,
          config.salt);
    }
    return placeCrop(level, chunk, resource, state, config.salt);
  }

  private boolean placeOre(
      WorldGenLevel level,
      ChunkPos chunk,
      ResourceConfig resource,
      BlockState state,
      BlockState deepslateState,
      long salt) {
    int minX = chunk.getMinBlockX();
    int maxX = chunk.getMaxBlockX();
    int minZ = chunk.getMinBlockZ();
    int maxZ = chunk.getMaxBlockZ();
    int minY = Math.max(resource.minY, level.getMinY());
    int maxY = Math.min(resource.maxY, level.getMinY() + level.getHeight() - 1);
    if (minY > maxY) {
      return false;
    }
    boolean placedAny = false;
    for (int cluster = 0; cluster < resource.clustersPerChunk; cluster++) {
      RandomSource random =
          RandomSource.create(
              RegionMath.randomSeed(
                  level.getSeed(), salt, chunk.x(), chunk.z(), resource.id, "ore-" + cluster));
      int radius = Math.max(1, (int) Math.ceil(Math.cbrt(resource.clusterSize)));
      int radiusY = Math.max(1, (radius + 1) / 2);
      int horizontalMargin = Math.min(radius, 7);
      int verticalMargin = Math.min(radiusY, (maxY - minY) / 2);
      int centerX = minX + horizontalMargin + random.nextInt(16 - horizontalMargin * 2);
      int centerZ = minZ + horizontalMargin + random.nextInt(16 - horizontalMargin * 2);
      int centerY = minY + verticalMargin + random.nextInt(maxY - minY + 1 - verticalMargin * 2);
      int placed = 0;
      int checks = 0;
      int maxChecks = Math.max(64, resource.clusterSize * 16);
      double ellipsoid = (double) radius * radius * radiusY * radiusY;
      while (placed < resource.clusterSize && checks < maxChecks) {
        checks++;
        int dx;
        int dy;
        int dz;
        do {
          dx = random.nextInt(radius * 2 + 1) - radius;
          dy = random.nextInt(radiusY * 2 + 1) - radiusY;
          dz = random.nextInt(radius * 2 + 1) - radius;
        } while ((double) dx * dx * radiusY * radiusY
                + (double) dy * dy * radius * radius
                + (double) dz * dz * radiusY * radiusY
            > ellipsoid);
        int x = centerX + dx;
        int y = centerY + dy;
        int z = centerZ + dz;
        if (x < minX || x > maxX || z < minZ || z > maxZ || y < minY || y > maxY) {
          continue;
        }
        BlockPos pos = new BlockPos(x, y, z);
        BlockState current = level.getBlockState(pos);
        BlockState target = null;
        if (current.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES)) {
          target = deepslateState;
        } else if (current.is(BlockTags.STONE_ORE_REPLACEABLES)) {
          target = state;
        }
        if (target == null || !biomeAllowsAt(level, pos, resource)) {
          continue;
        }
        setBlock(level, pos, target);
        placed++;
        placedAny = true;
      }
    }
    return placedAny;
  }

  private boolean placeCrop(
      WorldGenLevel level,
      ChunkPos chunk,
      ResourceConfig resource,
      BlockState cropState,
      long salt) {
    BlockState agedCrop = withMaxAge(cropState);
    int minX = chunk.getMinBlockX();
    int maxX = chunk.getMaxBlockX();
    int minZ = chunk.getMinBlockZ();
    int maxZ = chunk.getMaxBlockZ();
    boolean placedAny = false;
    for (int cluster = 0; cluster < resource.clustersPerChunk; cluster++) {
      RandomSource random =
          RandomSource.create(
              RegionMath.randomSeed(
                  level.getSeed(), salt, chunk.x(), chunk.z(), resource.id, "crop-" + cluster));
      int centerX = minX + random.nextInt(16);
      int centerZ = minZ + random.nextInt(16);
      int radius = Math.max(1, (int) Math.ceil(Math.sqrt(resource.clusterSize)));
      int placed = 0;
      int attempts = 0;
      int maxAttempts = Math.max(32, resource.clusterSize * 8);
      while (placed < resource.clusterSize && attempts < maxAttempts) {
        attempts++;
        int dx = random.nextInt(radius * 2 + 1) - radius;
        int dz = random.nextInt(radius * 2 + 1) - radius;
        if (dx * dx + dz * dz > radius * radius) {
          continue;
        }
        int x = centerX + dx;
        int z = centerZ + dz;
        if (x < minX || x > maxX || z < minZ || z > maxZ) {
          continue;
        }
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        if (y <= level.getMinY() || y >= level.getMinY() + level.getHeight()) {
          continue;
        }
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.getBlockState(pos).isAir()) {
          continue;
        }
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.is(BlockTags.DIRT) && !ground.is(BlockTags.GRASS_BLOCKS)) {
          continue;
        }
        BlockState target = agedCrop;
        boolean survives = target.canSurvive(level, pos);
        if (!survives) {
          BlockState farmland =
              Blocks.FARMLAND
                  .defaultBlockState()
                  .setValue(FarmlandBlock.MOISTURE, FarmlandBlock.MAX_MOISTURE);
          setBlock(level, below, farmland);
          survives = target.canSurvive(level, pos);
          if (!survives) {
            setBlock(level, below, ground);
            continue;
          }
        }
        if (survives) {
          setBlock(level, pos, target);
          placed++;
          placedAny = true;
        }
      }
    }
    return placedAny;
  }

  /**
   * Whether the resource's biome filter lets it generate at pos. A crop checks the surface biome at
   * the centre of pos's chunk, since a crop region's chunk is placed or skipped whole; an ore
   * checks the top of pos's column, or with {@code surfaceBiome} off the 3D biome at pos itself.
   */
  public static boolean biomeAllowsAt(LevelReader level, BlockPos pos, ResourceConfig resource) {
    if (resource.biomes == null || resource.biomes.isEmpty()) {
      return true;
    }
    int x = resource.isCrop() ? (pos.getX() & ~15) + 8 : pos.getX();
    int z = resource.isCrop() ? (pos.getZ() & ~15) + 8 : pos.getZ();
    int y =
        resource.isOre() && !resource.surfaceBiome
            ? pos.getY()
            : level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
    return biomeAllowed(level.getBiome(new BlockPos(x, y, z)), resource.biomes);
  }

  private static BlockState withMaxAge(BlockState state) {
    BlockState result = state;
    for (Property<?> property : state.getProperties()) {
      if (property instanceof IntegerProperty integerProperty
          && "age".equals(integerProperty.getName())) {
        int max = integerProperty.getPossibleValues().stream().max(Integer::compare).orElse(0);
        result = result.setValue(integerProperty, max);
      }
    }
    return result;
  }

  public static boolean biomeAllowed(Holder<Biome> biome, List<String> biomeFilters) {
    if (biomeFilters == null || biomeFilters.isEmpty()) {
      return true;
    }
    for (String filter : biomeFilters) {
      if (filter == null || filter.isBlank()) {
        continue;
      }
      if (filter.startsWith("#")) {
        Identifier location = Identifier.tryParse(filter.substring(1));
        if (location != null && biome.is(TagKey.create(Registries.BIOME, location))) {
          return true;
        }
      } else {
        Identifier location = Identifier.tryParse(filter);
        if (location != null && biome.is(location)) {
          return true;
        }
      }
    }
    return false;
  }

  private static BlockState resolveState(String blockId, boolean optional) {
    if (blockId == null || blockId.isBlank()) {
      return null;
    }
    Identifier location = Identifier.tryParse(blockId.trim());
    if (location == null) {
      return null;
    }
    Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(location);
    if (block.isEmpty() && !optional && WARNED_BLOCKS.add(blockId)) {
      RegionalResources.LOGGER.warn("Unknown block {} in Regional Resources config", blockId);
    }
    return block.map(Block::defaultBlockState).orElse(null);
  }
}
