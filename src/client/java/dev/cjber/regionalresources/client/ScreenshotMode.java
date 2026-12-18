package dev.cjber.regionalresources.client;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Captures the in-game screenshots in docs/screenshots when the REGIONAL_SCREENSHOT environment
 * variable is set. It builds a normal world, finds the regions the mod itself assigned and frames
 * them. Development aid only; it stays inactive otherwise.
 */
public final class ScreenshotMode {
  private static final double EYE_HEIGHT = 1.62;
  private static final int SEARCH_REGIONS = 10;
  private static final int MAX_CANDIDATES = 40;

  private enum Kind {
    /** Frame a shallow ore cluster exposed in a natural cliff cut. */
    ORE,
    /** Look at a wild crop patch with the HUD hidden. */
    CROP,
    /** Vista across a wild crop region in low warm light with the HUD hidden. */
    LEAD,
    /** Run the find command from a neighbouring region with chat shown. */
    FIND,
    /** Run the info command inside the region with chat shown. */
    INFO
  }

  private record Shot(
      String name, Kind kind, String resource, double distance, double height, double angle) {}

  private static final List<Shot> SHOTS =
      List.of(
          new Shot("iron-cluster", Kind.ORE, "iron", 3.8, 1.1, 0.0),
          new Shot("find-pumpkin", Kind.FIND, "pumpkin", 12.0, 4.0, 0.0),
          new Shot("pumpkin-region", Kind.LEAD, "pumpkin", 16.0, 3.0, 135.0),
          new Shot("sweet-berry-patch", Kind.CROP, "sweet_berry", 8.0, 3.0, 0.0),
          new Shot("region-info", Kind.INFO, "melon", 10.0, 4.0, 0.0));

  private record LeadScene(BlockPos center, int stepX, int stepZ, int faceDepth) {}

  private record LeadCluster(BlockPos center, int count, int gap, int drop, double score) {}

  private static boolean enabled;
  private static int state;
  private static int ticks;
  private static int shotIndex;
  private static int stage;
  private static volatile boolean setupDone;
  private static LeadScene leadScene;
  private static BlockPos cropTarget;

  /** Command to run as the player at frame time so its output shows in chat; empty for none. */
  private static String chatCommand = "";

  /** Position the chat command runs from, so the answer is about the region in view. */
  private static Vec3 chatPosition = Vec3.ZERO;

  private ScreenshotMode() {}

  public static void init() {
    enabled = System.getenv("REGIONAL_SCREENSHOT") != null;
    if (enabled) {
      ClientTickEvents.END_CLIENT_TICK.register(ScreenshotMode::tick);
    }
  }

  private static void tick(Minecraft client) {
    ticks++;
    switch (state) {
      case 0 -> {
        leadScene = null;
        cropTarget = null;
        if (ticks == 30) {
          client.getWindow().setWindowed(1920, 1080);
          client.options.tutorialStep = TutorialSteps.NONE;
          client.getTutorial().setStep(TutorialSteps.NONE);
          // A section that compiles just before the shot would still be fading in.
          client.options.chunkSectionFadeInTime().set(0.0);
        }
        if (ticks > 60
            && client.screen != null
            && client.getOverlay() == null
            && client.level == null) {
          try {
            client
                .createWorldOpenFlows()
                .createFreshLevel(
                    "regional-demo",
                    new LevelSettings(
                        "regional-demo",
                        GameType.CREATIVE,
                        new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                        true,
                        WorldDataConfiguration.DEFAULT),
                    new WorldOptions(2026L, false, false),
                    ScreenshotMode::normalDimensions,
                    null);
          } catch (RuntimeException exception) {
            RegionalResources.LOGGER.error("Screenshot world could not be created", exception);
            client.stop();
          }
          state = 1;
          ticks = 0;
        }
      }
      case 1 -> {
        if (client.player != null && client.level != null) {
          state = 2;
          ticks = 0;
        }
      }
      case 2 -> tickScene(client);
      default -> {}
    }
  }

  private static WorldDimensions normalDimensions(HolderLookup.Provider registries) {
    return WorldPresets.createNormalWorldDimensions(registries);
  }

  private static void tickScene(Minecraft client) {
    IntegratedServer server = client.getSingleplayerServer();
    if (server == null || client.player == null) {
      return;
    }
    if (shotIndex >= SHOTS.size()) {
      RegionalResources.LOGGER.info("Screenshots captured");
      client.stop();
      return;
    }
    Shot shot = SHOTS.get(shotIndex);
    client.player.getAbilities().flying = true;
    if (stage == 0 && ticks >= 20) {
      client.options.hideGui =
          shot.kind == Kind.ORE || shot.kind == Kind.CROP || shot.kind == Kind.LEAD;
      setupDone = false;
      runSetup(server, shot);
      stage = 1;
      ticks = 0;
    } else if (stage == 1 && ticks >= 20 && setupDone && sceneRendered(client, shot)) {
      runFrame(server);
      stage = 2;
      ticks = 0;
    } else if (stage == 2 && ticks >= 100 && sceneRendered(client, shot)) {
      Screenshot.grab(
          client.gameDirectory, shot.name + ".png", client.getMainRenderTarget(), 1, message -> {});
      stage = 3;
      ticks = 0;
    } else if (stage == 3 && ticks >= 10) {
      shotIndex++;
      stage = 0;
      ticks = 0;
    }
  }

  /**
   * True once every section in view has compiled, so no distant terrain is missing from the shot.
   * After a minute it gives up with a warning rather than stall the capture.
   */
  private static boolean sceneRendered(Minecraft client, Shot shot) {
    if (client.levelRenderer.hasRenderedAllSections()) {
      return true;
    }
    if (ticks < 1200) {
      return false;
    }
    RegionalResources.LOGGER.warn("{} still had sections compiling after a minute", shot.name);
    return true;
  }

  /** Finds the shot's scene on the server and teleports the player to its camera position. */
  private static void runSetup(IntegratedServer server, Shot shot) {
    server.execute(() -> {
      try {
        ServerLevel level = server.overworld();
        for (String command :
            new String[] {
              "gamemode creative @a",
              "time set noon",
              "weather clear",
              "gamerule doDaylightCycle false",
              "gamerule doWeatherCycle false",
              "gamerule doMobSpawning false",
              "kill @e[type=!player]",
              "effect clear @a"
            }) {
          runCommand(server, level, command);
        }
        if (shot.kind == Kind.LEAD) {
          runCommand(server, level, "time set 11700");
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
          player.getAbilities().flying = true;
          player.onUpdateAbilities();
        }
        RegionalConfig config = RegionalResources.config();
        ResourceConfig resource = resourceById(config, shot.resource);
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(resource.block));
        Block deepslateBlock =
            resource.isOre()
                ? BuiltInRegistries.BLOCK.getValue(Identifier.parse(resource.deepslateBlock))
                : block;
        chatCommand = "";
        if (shot.kind == Kind.ORE) {
          if (frameLeadScene(server, level, config, resource, block, deepslateBlock, shot)) {
            return;
          }
        } else if (shot.kind == Kind.LEAD) {
          if (frameLeadShot(server, level, shot)) {
            return;
          }
        } else {
          List<int[]> candidates = candidateRegions(config, level.getSeed(), shot.resource);
          for (int[] region : candidates) {
            if (frameRegion(server, level, config, resource, block, deepslateBlock, region, shot)) {
              return;
            }
          }
        }
        RegionalResources.LOGGER.error("No usable region for {}", shot.name);
      } finally {
        setupDone = true;
      }
    });
  }

  private static void runFrame(IntegratedServer server) {
    if (chatCommand.isEmpty()) {
      return;
    }
    server.execute(() -> {
      ServerPlayer player = server.getPlayerList().getPlayers().get(0);
      server
          .getCommands()
          .performPrefixedCommand(
              player
                  .createCommandSourceStack()
                  .withPosition(chatPosition)
                  .withPermission(PermissionSet.ALL_PERMISSIONS),
              chatCommand);
    });
  }

  private static ResourceConfig resourceById(RegionalConfig config, String id) {
    for (ResourceConfig resource : config.resources) {
      if (resource.id.equals(id)) {
        return resource;
      }
    }
    throw new IllegalStateException("Unknown resource " + id);
  }

  /** Regions assigned to the resource, nearest to the world origin first. */
  private static List<int[]> candidateRegions(RegionalConfig config, long seed, String id) {
    int target = config.resources.indexOf(resourceById(config, id));
    List<int[]> regions = new ArrayList<>();
    for (int x = -SEARCH_REGIONS; x <= SEARCH_REGIONS; x++) {
      for (int z = -SEARCH_REGIONS; z <= SEARCH_REGIONS; z++) {
        if (assigned(config, seed, x, z) == target) {
          regions.add(new int[] {x, z});
        }
      }
    }
    regions.sort(Comparator.comparingInt(region -> region[0] * region[0] + region[1] * region[1]));
    return regions.subList(0, Math.min(MAX_CANDIDATES, regions.size()));
  }

  private static int assigned(RegionalConfig config, long seed, int regionX, int regionZ) {
    return RegionMath.selectResource(
        seed,
        config.salt,
        regionX,
        regionZ,
        RegionalResources.weightedResources(config),
        config.emptyWeight);
  }

  /** Finds a shallow real ore cluster in a hillside and exposes it in a natural cliff cut. */
  private static boolean frameLeadScene(
      IntegratedServer server,
      ServerLevel level,
      RegionalConfig config,
      ResourceConfig resource,
      Block block,
      Block deepslateBlock,
      Shot shot) {
    if (leadScene == null) {
      LeadCluster cluster = findLeadCluster(level, config, resource, block, deepslateBlock);
      if (cluster == null) {
        return false;
      }
      int[] view = chooseView(level, cluster.center());
      int faceDepth =
          carveLeadScene(level, cluster.center(), view[0], view[1], block, deepslateBlock);
      leadScene = new LeadScene(cluster.center(), view[0], view[1], faceDepth);
      RegionalResources.LOGGER.info(
          "Lead scene at {} with {} nearby ores, surface gap {}, open side ({}, {}), drop {}, face depth {}",
          cluster.center(),
          cluster.count(),
          cluster.gap(),
          view[0],
          view[1],
          cluster.drop(),
          faceDepth);
    }
    LeadScene scene = leadScene;
    double radians = Math.toRadians(shot.angle);
    double cos = Math.cos(radians);
    double sin = Math.sin(radians);
    double vx = scene.stepX() * cos - scene.stepZ() * sin;
    double vz = scene.stepX() * sin + scene.stepZ() * cos;
    Vec3 target = Vec3.atCenterOf(scene.center()).add(0.0, 0.2, 0.0);
    double away = scene.faceDepth() + shot.distance;
    Vec3 eye =
        new Vec3(target.x + vx * away, scene.center().getY() + shot.height, target.z + vz * away);
    runCommand(server, level, "time set " + (scene.stepX() > 0 ? 1000 : 11000));
    clearCameraSpace(level, eye);
    runCommand(server, level, look(eye, target));
    RegionalResources.LOGGER.info("{} framed at {} from {}", shot.name, scene.center(), eye);
    return true;
  }

  private static void clearCameraSpace(ServerLevel level, Vec3 eye) {
    BlockPos feet = BlockPos.containing(eye.x, eye.y - EYE_HEIGHT, eye.z);
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 2; dy++) {
        for (int dz = -1; dz <= 1; dz++) {
          BlockPos pos = feet.offset(dx, dy, dz);
          if (!level.getBlockState(pos).isAir()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
          }
        }
      }
    }
  }

  private static LeadCluster findLeadCluster(
      ServerLevel level,
      RegionalConfig config,
      ResourceConfig resource,
      Block block,
      Block deepslateBlock) {
    List<int[]> regions = candidateRegions(config, level.getSeed(), resource.id);
    LeadCluster best = null;
    int checked = 0;
    for (int[] region : regions) {
      if (checked++ >= 12) {
        break;
      }
      LeadCluster candidate =
          bestClusterInRegion(level, config, region, resource, block, deepslateBlock);
      if (candidate != null && (best == null || candidate.score() > best.score())) {
        best = candidate;
      }
      if (best != null
          && best.count() >= 14
          && best.gap() >= 7
          && best.gap() <= 9
          && best.drop() >= 2) {
        break;
      }
    }
    return best;
  }

  private static LeadCluster bestClusterInRegion(
      ServerLevel level,
      RegionalConfig config,
      int[] region,
      ResourceConfig resource,
      Block block,
      Block deepslateBlock) {
    int centerChunkX = region[0] * config.regionChunks + config.regionChunks / 2;
    int centerChunkZ = region[1] * config.regionChunks + config.regionChunks / 2;
    int scanMinY = Math.max(resource.minY, 30);
    int scanMaxY = Math.min(resource.maxY, 85);
    List<BlockPos> ores = new ArrayList<>();
    for (int chunkX = centerChunkX - 2; chunkX <= centerChunkX + 1; chunkX++) {
      for (int chunkZ = centerChunkZ - 2; chunkZ <= centerChunkZ + 1; chunkZ++) {
        level.getChunk(chunkX, chunkZ);
        for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
          for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
            for (int y = scanMinY; y <= scanMaxY; y++) {
              Block current = level.getBlockState(new BlockPos(x, y, z)).getBlock();
              if (current == block || current == deepslateBlock) {
                ores.add(new BlockPos(x, y, z));
              }
            }
          }
        }
      }
    }
    if (ores.isEmpty()) {
      return null;
    }
    LeadCluster best = null;
    double rejectedScore = Double.NEGATIVE_INFINITY;
    for (BlockPos pos : ores) {
      int count = 0;
      int minX = pos.getX();
      int maxX = pos.getX();
      int minY = pos.getY();
      int maxY = pos.getY();
      int minZ = pos.getZ();
      int maxZ = pos.getZ();
      for (BlockPos other : ores) {
        if (Math.abs(other.getX() - pos.getX()) <= 3
            && Math.abs(other.getY() - pos.getY()) <= 3
            && Math.abs(other.getZ() - pos.getZ()) <= 3) {
          count++;
          minX = Math.min(minX, other.getX());
          maxX = Math.max(maxX, other.getX());
          minY = Math.min(minY, other.getY());
          maxY = Math.max(maxY, other.getY());
          minZ = Math.min(minZ, other.getZ());
          maxZ = Math.max(maxZ, other.getZ());
        }
      }
      if (count < 8) {
        continue;
      }
      BlockPos center = new BlockPos((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
      int surfaceY = groundY(level, center.getX(), center.getZ());
      int gap = surfaceY - center.getY();
      if (gap < 6 || gap > 14 || !dryGround(level, center.getX(), surfaceY, center.getZ())) {
        continue;
      }
      int drop = 0;
      int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      for (int[] dir : dirs) {
        int x = center.getX() + dir[0] * 6;
        int z = center.getZ() + dir[1] * 6;
        level.getChunk(x >> 4, z >> 4);
        drop = Math.max(drop, surfaceY - groundY(level, x, z));
      }
      double score = count * 4.0 - Math.abs(gap - 8) * 3.0 + drop * 2.0;
      if (level
          .getBlockState(new BlockPos(center.getX(), surfaceY, center.getZ()))
          .is(Blocks.GRASS_BLOCK)) {
        score += 4.0;
      }
      if ((best != null && score <= best.score()) || score <= rejectedScore) {
        continue;
      }
      if (!dryArea(level, center.getX(), center.getY(), center.getZ())) {
        rejectedScore = score;
        continue;
      }
      best = new LeadCluster(center, count, gap, drop, score);
    }
    return best;
  }

  private static boolean dryGround(ServerLevel level, int x, int y, int z) {
    for (int dy = -1; dy <= 1; dy++) {
      if (!level.getBlockState(new BlockPos(x, y + dy, z)).getFluidState().isEmpty()) {
        return false;
      }
    }
    return !level.getBlockState(new BlockPos(x, y, z)).isAir();
  }

  /** Terrain surface under any trees, so logs and leaves do not count as ground. */
  private static int groundY(ServerLevel level, int x, int z) {
    int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
    int minY = level.getMinY();
    while (y > minY) {
      BlockPos pos = new BlockPos(x, y, z);
      BlockState state = level.getBlockState(pos);
      if (!state.isAir()
          && !state.is(BlockTags.LOGS)
          && !state.is(BlockTags.LEAVES)
          && state.isSolidRender()) {
        return y;
      }
      y--;
    }
    return y;
  }

  private static boolean dryArea(ServerLevel level, int x, int y, int z) {
    int radius = 13;
    for (int chunkX = (x - radius) >> 4; chunkX <= (x + radius) >> 4; chunkX++) {
      for (int chunkZ = (z - radius) >> 4; chunkZ <= (z + radius) >> 4; chunkZ++) {
        level.getChunk(chunkX, chunkZ);
      }
    }
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        for (int dy = -6; dy <= 16; dy++) {
          if (!level
              .getBlockState(new BlockPos(x + dx, y + dy, z + dz))
              .getFluidState()
              .isEmpty()) {
            return false;
          }
        }
      }
    }
    return true;
  }

  /** Picks the side of the deposit that opens downhill toward the most open, dry ground. */
  private static int[] chooseView(ServerLevel level, BlockPos center) {
    int cx = center.getX();
    int cz = center.getZ();
    for (int dx = -1; dx <= 1; dx++) {
      for (int dz = -1; dz <= 1; dz++) {
        level.getChunk(Math.floorDiv(cx, 16) + dx, Math.floorDiv(cz, 16) + dz);
      }
    }
    int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    int[] best = dirs[0];
    double bestScore = Double.MAX_VALUE;
    for (int[] dir : dirs) {
      double sum = 0.0;
      int samples = 0;
      boolean wet = false;
      for (int dist = 2; dist <= 9; dist++) {
        for (int lat = -2; lat <= 2; lat++) {
          int x = cx + dir[0] * dist - dir[1] * lat;
          int z = cz + dir[1] * dist + dir[0] * lat;
          int height = groundY(level, x, z) + 1;
          BlockPos ground = new BlockPos(x, height - 1, z);
          if (!level.getBlockState(ground).getFluidState().isEmpty()) {
            wet = true;
          }
          sum += height;
          samples++;
        }
      }
      double score = sum / samples - (Math.abs(dir[0]) == 1 ? 1.0 : 0.0) + (wet ? 12.0 : 0.0);
      if (score < bestScore) {
        bestScore = score;
        best = dir;
      }
    }
    return best;
  }

  /**
   * Cuts an open ravine into the hillside around the real ore cluster. Every ray toward the viewer
   * exposes its frontmost ore block flush in the rock face, and the face bulges around the vein.
   */
  private static int carveLeadScene(
      ServerLevel level, BlockPos center, int stepX, int stepZ, Block ore, Block deepslateOre) {
    int cx = center.getX();
    int cy = center.getY();
    int cz = center.getZ();
    for (int dx = -2; dx <= 2; dx++) {
      for (int dz = -2; dz <= 2; dz++) {
        level.getChunk(Math.floorDiv(cx, 16) + dx, Math.floorDiv(cz, 16) + dz);
      }
    }
    int ux = -stepZ;
    int uz = stepX;
    List<BlockPos> cluster = new ArrayList<>();
    Set<Long> clusterBlocks = new HashSet<>();
    Map<Long, Integer> rayDepth = new HashMap<>();
    List<int[]> oreRays = new ArrayList<>();
    int faceDepth = Integer.MIN_VALUE;
    for (int dx = -5; dx <= 5; dx++) {
      for (int dz = -5; dz <= 5; dz++) {
        for (int dy = -4; dy <= 4; dy++) {
          BlockPos pos = new BlockPos(cx + dx, cy + dy, cz + dz);
          if (isOre(level, pos, ore, deepslateOre)) {
            cluster.add(pos);
            clusterBlocks.add(pos.asLong());
            int lateral = dx * ux + dz * uz;
            int depth = dx * stepX + dz * stepZ;
            rayDepth.merge(rayKey(lateral, pos.getY()), depth, Math::max);
            oreRays.add(new int[] {lateral, pos.getY(), depth});
            faceDepth = Math.max(faceDepth, depth);
          }
        }
      }
    }
    if (cluster.isEmpty()) {
      return 0;
    }
    RegionalResources.LOGGER.info(
        "Carving {} ore blocks over {} rays, face depth {}",
        cluster.size(),
        rayDepth.size(),
        faceDepth);
    for (int x = cx - 20; x <= cx + 20; x++) {
      for (int z = cz - 20; z <= cz + 20; z++) {
        int dx = x - cx;
        int dz = z - cz;
        int depth = dx * stepX + dz * stepZ;
        int lateral = dx * ux + dz * uz;
        if (depth < -12 || depth > 15) {
          continue;
        }
        int absLateral = Math.abs(lateral);
        double baseWidth = 10.0 - Math.max(0, depth - 4) * 0.4 + 0.75 * jag(lateral, 17, depth);
        if (absLateral > baseWidth + 7.0) {
          continue;
        }
        int ground = groundY(level, x, z);
        int floorY =
            cy
                - 3
                + (int) Math.floor(Math.max(0, depth - 1) * 0.55)
                + Math.max(0, absLateral - 4)
                + (jag(x, 31, z) > 0 ? 1 : 0);
        if (floorY >= ground) {
          continue;
        }
        int top = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 3, cy + 18);
        for (int y = floorY + 1; y <= top; y++) {
          double width = baseWidth + Math.max(0, y - (cy - 1)) * 0.7;
          boolean inside = absLateral <= width;
          if (!inside) {
            continue;
          }
          BlockPos pos = new BlockPos(x, y, z);
          BlockState state = level.getBlockState(pos);
          if (state.isAir()) {
            continue;
          }
          Integer oreDepth = rayDepth.get(rayKey(lateral, y));
          int wallDepth;
          if (oreDepth != null) {
            wallDepth = oreDepth;
          } else {
            int recede = (Math.max(0, absLateral - 4) * 2) / 3;
            wallDepth = -1 + Math.max(0, jag(lateral, y, 73)) - recede;
            for (int[] piece : oreRays) {
              int dist = Math.max(Math.abs(piece[0] - lateral), Math.abs(piece[1] - y));
              if (dist <= 3) {
                wallDepth = Math.max(wallDepth, piece[2] - dist);
              }
            }
          }
          if (depth <= wallDepth) {
            continue;
          }
          Block current = state.getBlock();
          if (current == ore || current == deepslateOre) {
            if (clusterBlocks.contains(pos.asLong())) {
              continue;
            }
          }
          level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
      }
    }
    int lateralMin = -8;
    int lateralMax = 8;
    int yMin = cy - 4;
    int yMax = cy + 4;
    int[][] frontDepth = new int[lateralMax - lateralMin + 1][yMax - yMin + 1];
    for (int lateral = lateralMin; lateral <= lateralMax; lateral++) {
      for (int y = yMin; y <= yMax; y++) {
        int front = Integer.MIN_VALUE;
        int x = cx + lateral * ux;
        int z = cz + lateral * uz;
        for (int depth = 15; depth >= -12; depth--) {
          if (!level.getBlockState(new BlockPos(x + depth * stepX, y, z + depth * stepZ)).isAir()) {
            front = depth;
            break;
          }
        }
        frontDepth[lateral - lateralMin][y - yMin] = front;
      }
    }
    for (int lateral = lateralMin + 1; lateral <= lateralMax - 1; lateral++) {
      for (int y = yMin; y <= yMax; y++) {
        int middle = frontDepth[lateral - lateralMin][y - yMin];
        int left = frontDepth[lateral - 1 - lateralMin][y - yMin];
        int right = frontDepth[lateral + 1 - lateralMin][y - yMin];
        if (middle == Integer.MIN_VALUE || left <= middle || right <= middle) {
          continue;
        }
        int fillDepth = Math.min(left, right);
        for (int depth = middle + 1; depth <= fillDepth; depth++) {
          BlockPos pos =
              new BlockPos(cx + depth * stepX + lateral * ux, y, cz + depth * stepZ + lateral * uz);
          if (level.getBlockState(pos).isAir()) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
          }
        }
      }
    }
    return faceDepth;
  }

  private static long rayKey(int lateral, int y) {
    return ((long) lateral << 32) | (y & 0xffffffffL);
  }

  private static boolean isOre(ServerLevel level, BlockPos pos, Block ore, Block deepslateOre) {
    Block block = level.getBlockState(pos).getBlock();
    return block == ore || block == deepslateOre;
  }

  private static int jag(int a, int b, int c) {
    int hash = a * 73856093 ^ b * 19349663 ^ c * 83492791;
    hash = (hash ^ (hash >>> 13)) * 0x5bd1e995;
    hash ^= hash >>> 15;
    return Math.floorMod(hash, 3) - 1;
  }

  private static boolean frameRegion(
      MinecraftServer server,
      ServerLevel level,
      RegionalConfig config,
      ResourceConfig resource,
      Block block,
      Block deepslateBlock,
      int[] region,
      Shot shot) {
    int centerChunkX = region[0] * config.regionChunks + config.regionChunks / 2;
    int centerChunkZ = region[1] * config.regionChunks + config.regionChunks / 2;
    Set<Long> found = new HashSet<>();
    for (int chunkX = centerChunkX - 2; chunkX <= centerChunkX + 1; chunkX++) {
      for (int chunkZ = centerChunkZ - 2; chunkZ <= centerChunkZ + 1; chunkZ++) {
        level.getChunk(chunkX, chunkZ);
        int minY = level.getSeaLevel() - 4;
        int maxY = level.getSeaLevel() + 70;
        for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
          for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
            for (int y = minY; y <= maxY; y++) {
              Block current = level.getBlockState(new BlockPos(x, y, z)).getBlock();
              if (current == block || current == deepslateBlock) {
                found.add(BlockPos.asLong(x, y, z));
              }
            }
          }
        }
      }
    }
    int radius = 4;
    BlockPos best = null;
    int bestCount = 0;
    for (long packed : found) {
      BlockPos pos = BlockPos.of(packed);
      int count = 0;
      for (long other : found) {
        BlockPos near = BlockPos.of(other);
        if (Math.abs(near.getX() - pos.getX()) <= radius
            && Math.abs(near.getY() - pos.getY()) <= radius
            && Math.abs(near.getZ() - pos.getZ()) <= radius) {
          count++;
        }
      }
      if (count > bestCount) {
        bestCount = count;
        best = pos;
      }
    }
    int needed = Math.min(resource.clusterSize - 2, 7);
    if (best == null || bestCount < needed) {
      return false;
    }
    if (shot.kind == Kind.FIND && best.getY() < level.getSeaLevel() + 10) {
      return false;
    }
    Vec3 target = Vec3.atCenterOf(best);
    if (shot.kind == Kind.INFO) {
      chatCommand = "regional_resources info";
      chatPosition = Vec3.atCenterOf(best);
    }
    Vec3 eye = chooseEye(server, level, target, shot);
    if (eye == null) {
      return false;
    }
    if (shot.kind == Kind.FIND) {
      if (!prepareFind(config, level, resource, region)) {
        return false;
      }
      cropTarget = best;
    }
    runCommand(server, level, look(eye, target));
    RegionalResources.LOGGER.info(
        "{} framed at {} in region {}, {} ({} blocks)",
        shot.name,
        best,
        region[0],
        region[1],
        bestCount);
    return true;
  }

  /**
   * Camera on a ring around the target, with an unobstructed line of sight to the target and the
   * blocks around it, so foliage and hills stay out of the frame.
   */
  private static Vec3 chooseEye(MinecraftServer server, ServerLevel level, Vec3 target, Shot shot) {
    ServerPlayer player = server.getPlayerList().getPlayers().get(0);
    for (double scale : new double[] {1.0, 1.4, 0.8}) {
      for (int step = 0; step < 16; step++) {
        double angle = Math.toRadians(45.0 + step * 22.5);
        Vec3 eye =
            new Vec3(
                target.x + Math.cos(angle) * shot.distance * scale,
                target.y + shot.height,
                target.z + Math.sin(angle) * shot.distance * scale);
        if (roomAround(level, eye) && canSeeArea(level, player, eye, target)) {
          return eye;
        }
      }
    }
    return null;
  }

  /**
   * Camera on the slope at a chosen azimuth and height above the target, raised over local ground.
   */
  private static boolean frameLeadShot(MinecraftServer server, ServerLevel level, Shot shot) {
    if (cropTarget == null) {
      RegionalResources.LOGGER.error("No find-pumpkin scene for {}", shot.name);
      return false;
    }
    Vec3 target = Vec3.atCenterOf(cropTarget);
    Vec3 eye = chooseLeadEye(server, level, target, shot);
    if (eye == null) {
      eye = chooseEye(server, level, target, shot);
    }
    if (eye == null) {
      RegionalResources.LOGGER.error("No clear camera for {} at {}", shot.name, cropTarget);
      return false;
    }
    runCommand(server, level, look(eye, target));
    RegionalResources.LOGGER.info("{} framed at {} from {}", shot.name, cropTarget, eye);
    return true;
  }

  private static Vec3 chooseLeadEye(
      MinecraftServer server, ServerLevel level, Vec3 target, Shot shot) {
    ServerPlayer player = server.getPlayerList().getPlayers().get(0);
    for (double angleOffset : new double[] {0.0, -10.0, 10.0, -20.0, 20.0}) {
      double radians = Math.toRadians(shot.angle + angleOffset);
      double cos = Math.cos(radians);
      double sin = Math.sin(radians);
      for (double lateral : new double[] {0.0, 2.0, -2.0, 4.0, -4.0}) {
        for (double scale : new double[] {1.0, 0.85, 1.15, 0.7, 1.3}) {
          for (double lift : new double[] {0.0, 1.5, 3.0, 4.5, 6.0, 9.0, 12.0, 15.0}) {
            double radius = shot.distance * scale;
            double x = target.x + cos * radius - sin * lateral;
            double z = target.z + sin * radius + cos * lateral;
            int ground = groundY(level, (int) Math.floor(x), (int) Math.floor(z));
            double y = Math.max(target.y + shot.height + lift, ground + 3.0);
            Vec3 eye = new Vec3(x, y, z);
            if (roomAround(level, eye) && canSeeArea(level, player, eye, target)) {
              return eye;
            }
          }
        }
      }
    }
    return null;
  }

  /** True when the eye sees the target and a spread of points around it without obstruction. */
  private static boolean canSeeArea(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 target) {
    for (int dx = -2; dx <= 2; dx += 2) {
      for (int dz = -2; dz <= 2; dz += 2) {
        Vec3 sample = target.add(dx, 0.0, dz);
        HitResult hit =
            level.clip(
                new ClipContext(
                    eye, sample, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean clear =
            hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(sample) < 2.25;
        if (!clear) {
          return false;
        }
      }
    }
    return true;
  }

  /** True when the camera block and its neighbours hold no blocks that would fill the view. */
  private static boolean roomAround(ServerLevel level, Vec3 eye) {
    BlockPos centre = BlockPos.containing(eye);
    for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1))) {
      if (!level.getBlockState(pos).isAir()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Picks a neighbouring region whose nearest region of the resource is this one and stores the
   * find command to run from its centre, so the chat answer names the region in view.
   */
  private static boolean prepareFind(
      RegionalConfig config, ServerLevel level, ResourceConfig resource, int[] region) {
    int index = config.resources.indexOf(resource);
    int size = config.regionChunks * 16;
    for (int dx = -1; dx <= 1; dx++) {
      for (int dz = -1; dz <= 1; dz++) {
        if (dx == 0 && dz == 0) {
          continue;
        }
        int startX = region[0] + dx;
        int startZ = region[1] + dz;
        RegionMath.FoundRegion nearest =
            RegionMath.findNearest(
                level.getSeed(),
                config.salt,
                startX,
                startZ,
                index,
                RegionalResources.weightedResources(config),
                config.emptyWeight,
                8);
        if (assigned(config, level.getSeed(), startX, startZ) != index
            && nearest != null
            && nearest.regionX() == region[0]
            && nearest.regionZ() == region[1]) {
          chatCommand = "regional_resources find " + resource.id + " 8";
          chatPosition = new Vec3(startX * size + size / 2.0, 100.0, startZ * size + size / 2.0);
          return true;
        }
      }
    }
    return false;
  }

  /** Teleports the player so the camera (eye) sits at the first point, looking at the second. */
  private static String look(Vec3 eye, Vec3 target) {
    double dx = target.x - eye.x;
    double dy = target.y - eye.y;
    double dz = target.z - eye.z;
    double yaw = Math.toDegrees(Math.atan2(-dx, dz));
    double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    return String.format(
        Locale.ROOT,
        "tp @a %.2f %.2f %.2f %.2f %.2f",
        eye.x,
        eye.y - EYE_HEIGHT,
        eye.z,
        yaw,
        pitch);
  }

  private static void runCommand(MinecraftServer server, ServerLevel level, String command) {
    server
        .getCommands()
        .performPrefixedCommand(
            server.createCommandSourceStack().withLevel(level).withSuppressedOutput(), command);
  }
}
