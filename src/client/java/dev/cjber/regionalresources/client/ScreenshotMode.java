package dev.cjber.regionalresources.client;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.item.ProspectorsCompassItem;
import dev.cjber.regionalresources.world.RegionMath;
import dev.cjber.regionalresources.world.RegionSearch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
    /** Cut a cavity around an ore cluster and look into it. */
    ORE,
    /** Look at a wild crop patch with the HUD hidden. */
    CROP,
    /** Run the find command from a neighbouring region with chat shown. */
    FIND,
    /** Run the info command inside the region with chat shown. */
    INFO,
    /** Stand beside a region edge holding the prospector's compass, HUD hidden. */
    BORDER,
    /** Use a tuned prospector's compass inside a region with the action bar shown. */
    COMPASS
  }

  /**
   * One capture. scanMin and scanMax bound the ore search in height; tuned is the resource the
   * compass is set to for a COMPASS shot; settle is how many ticks pass between the scene being
   * ready and the capture.
   */
  private record Shot(
      String name,
      Kind kind,
      String resource,
      double distance,
      double height,
      boolean nether,
      int scanMin,
      int scanMax,
      String tuned,
      int settle) {
    Shot(String name, Kind kind, String resource, double distance, double height) {
      this(name, kind, resource, distance, height, false, 8, 40, "", 80);
    }
  }

  private static final List<Shot> SHOTS =
      List.of(
          new Shot("iron-cluster", Kind.ORE, "iron", 7.0, 3.0),
          new Shot("find-pumpkin", Kind.FIND, "pumpkin", 12.0, 4.0),
          new Shot("sweet-berry-patch", Kind.CROP, "sweet_berry", 8.0, 3.0),
          new Shot("region-info", Kind.INFO, "melon", 10.0, 4.0),
          new Shot("region-border", Kind.BORDER, "iron", 0.0, 0.0),
          new Shot(
              "compass-reading", Kind.COMPASS, "melon", 10.0, 4.0, false, 8, 40, "diamond", 20),
          new Shot("nether-quartz", Kind.ORE, "nether_quartz", 7.0, 3.0, true, 34, 100, "", 80));

  private static boolean enabled;
  private static int state;
  private static int ticks;
  private static int shotIndex;
  private static int stage;

  /** Command to run as the player at frame time so its output shows in chat; empty for none. */
  private static String chatCommand = "";

  /** Position the chat command runs from, so the answer is about the region in view. */
  private static Vec3 chatPosition = Vec3.ZERO;

  /** Resource to tune the compass to before using it at frame time; empty for none. */
  private static String compassTuned = "";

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
        if (ticks == 30) {
          client.getWindow().setWindowed(1920, 1080);
          client.options.tutorialStep = TutorialSteps.NONE;
          client.getTutorial().setStep(TutorialSteps.NONE);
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
                        false,
                        Difficulty.PEACEFUL,
                        true,
                        new GameRules(),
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

  private static WorldDimensions normalDimensions(RegistryAccess registryAccess) {
    return registryAccess
        .registryOrThrow(Registries.WORLD_PRESET)
        .getOrThrow(WorldPresets.NORMAL)
        .createWorldDimensions();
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
          shot.kind == Kind.ORE || shot.kind == Kind.CROP || shot.kind == Kind.BORDER;
      runSetup(server, shot);
      stage = 1;
      ticks = 0;
    } else if (stage == 1 && ticks >= 400) {
      runFrame(server);
      stage = 2;
      ticks = 0;
    } else if (stage == 2 && ticks >= shot.settle) {
      Screenshot.grab(
          client.gameDirectory, shot.name + ".png", client.getMainRenderTarget(), message -> {});
      stage = 3;
      ticks = 0;
    } else if (stage == 3 && ticks >= 10) {
      shotIndex++;
      stage = 0;
      ticks = 0;
    }
  }

  /** Finds the shot's scene on the server and teleports the player to its camera position. */
  private static void runSetup(IntegratedServer server, Shot shot) {
    server.execute(() -> {
      ServerLevel level = shot.nether ? server.getLevel(Level.NETHER) : server.overworld();
      for (String command :
          new String[] {
            "gamemode creative @a",
            "time set noon",
            "weather clear",
            "gamerule doDaylightCycle false",
            "gamerule doWeatherCycle false",
            "gamerule doMobSpawning false",
            "kill @e[type=!player]",
            "clear @a",
            shot.kind == Kind.ORE
                ? "effect give @a minecraft:night_vision infinite 0 true"
                : "effect clear @a"
          }) {
        runCommand(server, level, command);
      }
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
      }
      if (shot.kind == Kind.BORDER || shot.kind == Kind.COMPASS) {
        runCommand(server, level, "give @a regionalresources:prospectors_compass");
      }
      RegionalConfig config = RegionalResources.config();
      ResourceConfig resource = resourceById(config, shot.resource);
      Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(resource.block));
      Block deepslateBlock =
          resource.isOre() && !resource.deepslateBlock.isEmpty()
              ? BuiltInRegistries.BLOCK.get(ResourceLocation.parse(resource.deepslateBlock))
              : block;
      List<int[]> candidates = candidateRegions(config, level, shot.resource);
      chatCommand = "";
      compassTuned = shot.kind == Kind.COMPASS ? shot.tuned : "";
      for (int[] region : candidates) {
        boolean framed =
            shot.kind == Kind.BORDER
                ? frameBorder(server, level, config, region, shot)
                : frameRegion(server, level, config, resource, block, deepslateBlock, region, shot);
        if (framed) {
          return;
        }
      }
      RegionalResources.LOGGER.error("No usable region for {}", shot.name);
    });
  }

  private static void runFrame(IntegratedServer server) {
    server.execute(() -> {
      ServerPlayer player = server.getPlayerList().getPlayers().get(0);
      if (!chatCommand.isEmpty()) {
        server
            .getCommands()
            .performPrefixedCommand(
                player.createCommandSourceStack().withPosition(chatPosition).withPermission(4),
                chatCommand);
      }
      if (!compassTuned.isEmpty()) {
        ItemStack compass = player.getItemInHand(InteractionHand.MAIN_HAND);
        ProspectorsCompassItem.setTarget(compass, compassTuned);
        compass.use(player.serverLevel(), player, InteractionHand.MAIN_HAND);
      }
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
  private static List<int[]> candidateRegions(RegionalConfig config, ServerLevel level, String id) {
    long seed = level.getSeed();
    String dimension = RegionSearch.dimensionOf(level);
    int target = config.resources.indexOf(resourceById(config, id));
    List<int[]> regions = new ArrayList<>();
    for (int x = -SEARCH_REGIONS; x <= SEARCH_REGIONS; x++) {
      for (int z = -SEARCH_REGIONS; z <= SEARCH_REGIONS; z++) {
        if (assigned(config, seed, dimension, x, z) == target) {
          regions.add(new int[] {x, z});
        }
      }
    }
    regions.sort(Comparator.comparingInt(region -> region[0] * region[0] + region[1] * region[1]));
    return regions.subList(0, Math.min(MAX_CANDIDATES, regions.size()));
  }

  private static int assigned(
      RegionalConfig config, long seed, String dimension, int regionX, int regionZ) {
    return RegionMath.selectResource(
        seed,
        config.salt,
        regionX,
        regionZ,
        RegionalResources.weightedResources(config, dimension),
        config.emptyWeight);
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
        int minY =
            shot.kind == Kind.ORE ? Math.max(shot.scanMin, resource.minY) : level.getSeaLevel() - 4;
        int maxY =
            shot.kind == Kind.ORE
                ? Math.min(shot.scanMax, resource.maxY)
                : level.getSeaLevel() + 70;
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
    int radius = shot.kind == Kind.ORE ? 3 : 4;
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
    Vec3 target = Vec3.atCenterOf(best);
    if (shot.kind == Kind.ORE) {
      carveCavity(level, best, block, deepslateBlock);
    }
    if (shot.kind == Kind.INFO) {
      chatCommand = "regional_resources info";
      chatPosition = Vec3.atCenterOf(best);
    }
    Vec3 eye = chooseEye(server, level, target, shot);
    if (eye == null) {
      return false;
    }
    if (shot.kind == Kind.FIND && !prepareFind(config, level, resource, region)) {
      return false;
    }
    runCommand(server, level, look(eye, target.add(0.0, shot.kind == Kind.ORE ? 0.5 : 0.0, 0.0)));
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
   * Stands the player just inside the region's west edge, looking along it, on level open ground so
   * the dust the compass draws reads as a line. False when the ground there is rough or wet.
   */
  private static boolean frameBorder(
      MinecraftServer server, ServerLevel level, RegionalConfig config, int[] region, Shot shot) {
    int size = config.regionChunks * 16;
    int edgeX = region[0] * size;
    int middleZ = region[1] * size + size / 2;
    int lowest = Integer.MAX_VALUE;
    int highest = Integer.MIN_VALUE;
    for (int dz = -16; dz <= 16; dz += 8) {
      for (int dx = 0; dx <= 8; dx += 4) {
        level.getChunk(Math.floorDiv(edgeX + dx, 16), Math.floorDiv(middleZ + dz, 16));
        int y =
            level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, edgeX + dx, middleZ + dz);
        if (!level.getFluidState(new BlockPos(edgeX + dx, y - 1, middleZ + dz)).isEmpty()) {
          return false;
        }
        lowest = Math.min(lowest, y);
        highest = Math.max(highest, y);
      }
    }
    if (highest - lowest > 3) {
      return false;
    }
    Vec3 eye = new Vec3(edgeX + 5.0, highest + 4.0, middleZ - 14.0);
    Vec3 target = new Vec3(edgeX + 1.0, lowest + 1.0, middleZ + 20.0);
    runCommand(server, level, look(eye, target));
    RegionalResources.LOGGER.info("{} framed at region {}, {}", shot.name, region[0], region[1]);
    return true;
  }

  /** Removes everything but the ore around the cluster so the deposit stands in the open. */
  private static void carveCavity(
      ServerLevel level, BlockPos center, Block ore, Block deepslateOre) {
    for (int x = center.getX() - 8; x <= center.getX() + 8; x++) {
      for (int z = center.getZ() - 8; z <= center.getZ() + 8; z++) {
        for (int y = center.getY() - 1; y <= center.getY() + 6; y++) {
          BlockPos pos = new BlockPos(x, y, z);
          Block current = level.getBlockState(pos).getBlock();
          if (current != ore && current != deepslateOre) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
          }
        }
      }
    }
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
                RegionalResources.weightedResources(config, ResourceConfig.OVERWORLD),
                config.emptyWeight,
                8);
        if (assigned(config, level.getSeed(), ResourceConfig.OVERWORLD, startX, startZ) != index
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
