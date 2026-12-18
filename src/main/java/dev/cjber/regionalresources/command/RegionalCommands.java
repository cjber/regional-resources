package dev.cjber.regionalresources.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import dev.cjber.regionalresources.world.RegionMath;
import dev.cjber.regionalresources.world.RegionalFeature;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

public final class RegionalCommands {
  public static final int DEFAULT_FIND_RADIUS = 32;
  public static final int MAX_FIND_RADIUS = 256;

  private RegionalCommands() {}

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("regional_resources")
            .then(
                Commands.literal("reload")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(context -> reload(context)))
            .then(Commands.literal("info").executes(context -> info(context)))
            .then(
                Commands.literal("find")
                    .then(
                        Commands.argument("resource", StringArgumentType.word())
                            .suggests((context, builder) -> {
                              for (ResourceConfig resource : RegionalResources.config().resources) {
                                builder.suggest(resource.id);
                              }
                              return builder.buildFuture();
                            })
                            .executes(context -> find(context, DEFAULT_FIND_RADIUS))
                            .then(
                                Commands.argument(
                                        "radius", IntegerArgumentType.integer(1, MAX_FIND_RADIUS))
                                    .executes(context ->
                                        find(
                                            context,
                                            IntegerArgumentType.getInteger(context, "radius")))))));
  }

  private static int reload(CommandContext<CommandSourceStack> context) {
    boolean reloaded = RegionalResources.reloadConfig();
    if (reloaded) {
      int count = RegionalResources.config().resources.size();
      context
          .getSource()
          .sendSuccess(
              () ->
                  Component.translatableWithFallback(
                      "commands.regionalresources.reload.success",
                      "Regional Resources config reloaded with %s resources.",
                      count),
              false);
      return 1;
    }
    context
        .getSource()
        .sendSuccess(
            () ->
                Component.translatableWithFallback(
                    "commands.regionalresources.reload.failed",
                    "Regional Resources config failed to load; keeping the previous config."),
            false);
    return 0;
  }

  private static int info(CommandContext<CommandSourceStack> context) {
    CommandSourceStack source = context.getSource();
    ServerLevel level = source.getLevel();
    BlockPos pos = BlockPos.containing(source.getPosition());
    int chunkX = Math.floorDiv(pos.getX(), 16);
    int chunkZ = Math.floorDiv(pos.getZ(), 16);
    RegionalConfig config = RegionalResources.config();
    RegionMath.RegionKey region = RegionMath.regionOf(chunkX, chunkZ, config.regionChunks);
    int selected =
        RegionMath.selectResource(
            level.getSeed(),
            config.salt,
            region.x(),
            region.z(),
            RegionalResources.weightedResources(config),
            config.emptyWeight);
    Component resource =
        selected >= 0 && selected < config.resources.size()
            ? resourceLabel(config.resources.get(selected))
            : Component.translatableWithFallback("commands.regionalresources.none", "none");
    boolean allowed =
        selected < 0
            || selected >= config.resources.size()
            || biomeAllows(level, chunkX, chunkZ, config.resources.get(selected));
    String key =
        allowed ? "commands.regionalresources.info" : "commands.regionalresources.info.restricted";
    String fallback =
        allowed
            ? "Chunk %s, %s is in region %s, %s with resource: %s."
            : "Chunk %s, %s is in region %s, %s with resource: %s (does not generate in this biome).";
    Component message =
        Component.translatableWithFallback(
            key, fallback, chunkX, chunkZ, region.x(), region.z(), resource);
    source.sendSuccess(() -> message, false);
    return 1;
  }

  private static int find(CommandContext<CommandSourceStack> context, int radius) {
    CommandSourceStack source = context.getSource();
    String resourceId = StringArgumentType.getString(context, "resource");
    RegionalConfig config = RegionalResources.config();
    int target = -1;
    for (int i = 0; i < config.resources.size(); i++) {
      if (config.resources.get(i).id.equals(resourceId)) {
        target = i;
        break;
      }
    }
    if (target < 0) {
      List<String> ids = new ArrayList<>();
      for (ResourceConfig resource : config.resources) {
        ids.add(resource.id);
      }
      String configured = ids.isEmpty() ? "none" : String.join(", ", ids);
      Component message =
          Component.translatableWithFallback(
              "commands.regionalresources.find.unknown",
              "Unknown resource %s. Configured resources: %s.",
              resourceId,
              configured);
      source.sendFailure(message);
      return 0;
    }
    ServerLevel level = source.getLevel();
    BlockPos pos = BlockPos.containing(source.getPosition());
    int chunkX = Math.floorDiv(pos.getX(), 16);
    int chunkZ = Math.floorDiv(pos.getZ(), 16);
    RegionMath.RegionKey origin = RegionMath.regionOf(chunkX, chunkZ, config.regionChunks);
    RegionMath.FoundRegion found =
        RegionMath.findNearest(
            level.getSeed(),
            config.salt,
            origin.x(),
            origin.z(),
            target,
            RegionalResources.weightedResources(config),
            config.emptyWeight,
            radius);
    ResourceConfig chosen = config.resources.get(target);
    Component label = resourceLabel(chosen);
    if (found == null) {
      source.sendFailure(
          Component.translatableWithFallback(
              "commands.regionalresources.find.none",
              "No %s region within %s regions of here.",
              label,
              radius));
      return 0;
    }
    int regionSize = config.regionChunks * 16;
    int centerX = found.regionX() * regionSize + regionSize / 2;
    int centerZ = found.regionZ() * regionSize + regionSize / 2;
    long dx = (long) centerX - pos.getX();
    long dz = (long) centerZ - pos.getZ();
    long distance = Math.round(Math.sqrt((double) (dx * dx + dz * dz)));
    source.sendSuccess(
        () ->
            Component.translatableWithFallback(
                "commands.regionalresources.find.found",
                "Nearest %s is in region %s, %s around block %s, %s (%s blocks away).",
                label,
                found.regionX(),
                found.regionZ(),
                centerX,
                centerZ,
                distance),
        false);
    return 1;
  }

  private static boolean biomeAllows(
      ServerLevel level, int chunkX, int chunkZ, ResourceConfig resource) {
    if (resource.biomes == null || resource.biomes.isEmpty()) {
      return true;
    }
    int sampleX = chunkX * 16 + 8;
    int sampleZ = chunkZ * 16 + 8;
    int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, sampleX, sampleZ);
    boolean atSurface = !resource.isOre() || resource.surfaceBiome;
    int blockY = resource.isOre() ? Math.floorDiv(resource.minY + resource.maxY, 2) : surfaceY;
    int sampleY = RegionMath.biomeSampleY(surfaceY, blockY, atSurface);
    Holder<Biome> biome = level.getBiome(new BlockPos(sampleX, sampleY, sampleZ));
    return RegionalFeature.biomeAllowed(biome, resource.biomes);
  }

  private static Component resourceLabel(ResourceConfig resource) {
    return Component.translatableWithFallback(
        "commands.regionalresources.resource", "%s (%s)", resource.id, resource.type);
  }
}
